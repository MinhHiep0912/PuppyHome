package com.puppyshome.backend.fulfillment;

import com.puppyshome.backend.auth.AccessContext;
import com.puppyshome.backend.auth.AccessContextResolver;
import com.puppyshome.backend.auth.UserEntity;
import com.puppyshome.backend.auth.UserRepository;
import com.puppyshome.backend.audit.AuditService;
import com.puppyshome.backend.notification.NotificationEntity;
import com.puppyshome.backend.notification.NotificationService;
import com.puppyshome.backend.fulfillment.dto.FulfillmentDecisionRequest;
import com.puppyshome.backend.fulfillment.dto.FulfillmentDecisionResponse;
import com.puppyshome.backend.fulfillment.dto.FulfillmentEntryResponse;
import com.puppyshome.backend.fulfillment.dto.FulfillmentUpsertRequest;
import com.puppyshome.backend.servicerequest.ServiceRequestEntity;
import com.puppyshome.backend.servicerequest.ServiceRequestRepository;
import com.puppyshome.backend.task.TaskEntity;
import com.puppyshome.backend.task.TaskRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class FulfillmentService {

    private static final ZoneId APPLICATION_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ServiceRequestRepository serviceRequestRepository;
    private final DailyFulfillmentRepository fulfillmentRepository;
    private final FulfillmentCarryOverDecisionRepository decisionRepository;
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final AccessContextResolver accessContextResolver;
    private final FulfillmentPeriodCalculator periodCalculator;
    private final AuditService auditService;
    private final NotificationService notificationService;

    @PersistenceContext
    private EntityManager entityManager;

    public FulfillmentService(
            ServiceRequestRepository serviceRequestRepository,
            DailyFulfillmentRepository fulfillmentRepository,
            FulfillmentCarryOverDecisionRepository decisionRepository,
            TaskRepository taskRepository,
            UserRepository userRepository,
            AccessContextResolver accessContextResolver,
            FulfillmentPeriodCalculator periodCalculator,
            AuditService auditService,
            NotificationService notificationService) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.fulfillmentRepository = fulfillmentRepository;
        this.decisionRepository = decisionRepository;
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
        this.accessContextResolver = accessContextResolver;
        this.periodCalculator = periodCalculator;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<FulfillmentEntryResponse> getFulfillments(
            Authentication authentication,
            Long serviceRequestId) {
        AccessContext context = accessContextResolver.resolve(authentication);
        ServiceRequestEntity request = getAccessibleRequest(
                context, serviceRequestId);
        return buildTimeline(request);
    }

    @Transactional
    public FulfillmentEntryResponse upsertFulfillment(
            Authentication authentication,
            Long serviceRequestId,
            FulfillmentUpsertRequest request) {
        AccessContext context = accessContextResolver.resolve(authentication);
        if (!context.admin() && !context.employee()) {
            throw forbidden();
        }
        ServiceRequestEntity entity = serviceRequestRepository.findById(
                serviceRequestId)
                .orElseThrow(() -> notFound("Không tìm thấy Service Request."));
        requireInProgress(entity);

        UserEntity actor = userRepository.findById(context.userId())
                .orElseThrow(() -> notFound("Không tìm thấy người dùng."));

        List<FulfillmentPeriodCalculator.Period> periods = periodCalculator.computePeriods(
                entity.getStartAt(), entity.getEndAt());
        FulfillmentPeriodCalculator.Period period = periods.stream()
                .filter(candidate -> candidate.serviceDate()
                        .equals(request.serviceDate()))
                .findFirst()
                .orElseThrow(() -> conflict("FULFILLMENT_NOT_ALLOWED"));

        String result = normalizeResult(request.result());
        Optional<DailyFulfillmentEntity> existing = fulfillmentRepository
                .findByServiceRequest_IdAndServiceDate(
                        entity.getId(), request.serviceDate());
        String previousStatus = existing
                .map(DailyFulfillmentEntity::getStatus).orElse(null);
        String previousResult = existing
                .map(DailyFulfillmentEntity::getResult).orElse(null);

        DailyFulfillmentEntity saved;
        if (context.admin()) {
            if (existing.isEmpty()) {
                throw conflict("FULFILLMENT_NOT_ALLOWED");
            }
            saved = existing.get();
            saved.update(request.status(), result, actor);
        } else {
            requireCurrentAssignee(entity, context.userId());
            if (existing.isPresent()) {
                saved = existing.get();
                saved.update(request.status(), result, actor);
            } else {
                saved = new DailyFulfillmentEntity(
                        entity,
                        request.serviceDate(),
                        request.status(),
                        result,
                        actor,
                        actor);
            }
        }
        fulfillmentRepository.saveAndFlush(saved);
        entityManager.refresh(saved);
        Map<String, Object> fulfillmentBefore = new java.util.HashMap<>();
        fulfillmentBefore.put("status", previousStatus);
        fulfillmentBefore.put("result", previousResult);
        Map<String, Object> fulfillmentAfter = new java.util.HashMap<>();
        fulfillmentAfter.put("serviceRequestId", entity.getId());
        fulfillmentAfter.put("serviceDate", request.serviceDate().toString());
        fulfillmentAfter.put("status", saved.getStatus());
        fulfillmentAfter.put("result", saved.getResult());
        auditService.record(
                "FULFILLMENT_UPSERT",
                "DAILY_FULFILLMENT",
                saved.getId(),
                existing.isPresent() ? fulfillmentBefore : null,
                fulfillmentAfter,
                null);
        return toEntryResponse(saved, entity.getId(), period, nowInApplicationZone());
    }

    @Transactional
    public FulfillmentDecisionResponse createDecision(
            Authentication authentication,
            Long serviceRequestId,
            FulfillmentDecisionRequest request) {
        AccessContext context = accessContextResolver.resolve(authentication);
        if (!context.admin()) {
            throw forbidden();
        }
        ServiceRequestEntity entity = serviceRequestRepository
                .findByIdForUpdate(serviceRequestId)
                .orElseThrow(() -> notFound("Không tìm thấy Service Request."));
        requireInProgress(entity);

        LocalDateTime now = nowInApplicationZone();
        if (entity.getEndAt().isAfter(now)) {
            throw conflict("FULFILLMENT_NOT_ALLOWED");
        }

        LocalDateTime newEndAt;
        try {
            newEndAt = entity.getEndAt()
                    .plusDays(request.daysCompensated());
        } catch (DateTimeException exception) {
            throw badRequest("VALIDATION_ERROR");
        }

        UserEntity admin = userRepository.findById(context.userId())
                .orElseThrow(() -> notFound("Không tìm thấy người dùng."));

        FulfillmentCarryOverDecisionEntity decision = new FulfillmentCarryOverDecisionEntity(
                entity,
                admin,
                request.daysCompensated(),
                request.reason().trim(),
                now);
        decisionRepository.saveAndFlush(decision);

        entity.extendEndAt(newEndAt);
        serviceRequestRepository.saveAndFlush(entity);

        taskRepository.findByServiceRequest_Id(entity.getId())
                .ifPresent(task -> {
                    task.updateDeadlineAt(newEndAt);
                    taskRepository.saveAndFlush(task);
                });

        entityManager.refresh(decision);
        auditService.record(
                "FULFILLMENT_DECISION",
                "FULFILLMENT_DECISION",
                decision.getId(),
                Map.of("endAt", entity.getEndAt().minusDays(
                        request.daysCompensated()).toString()),
                Map.of(
                        "serviceRequestId", entity.getId(),
                        "daysCompensated", request.daysCompensated(),
                        "newEndAt", newEndAt.toString()),
                request.reason().trim());
        String decisionRef = "service-request:" + entity.getId();
        notificationService.notify(
                entity.getCustomerId(),
                NotificationEntity.TYPE_FULFILLMENT,
                "Yêu cầu dịch vụ #" + entity.getId()
                        + " được bù " + request.daysCompensated() + " ngày",
                decisionRef);
        taskRepository.findByServiceRequest_Id(entity.getId())
                .map(TaskEntity::getCurrentAssignee)
                .map(UserEntity::getId)
                .ifPresent(assigneeId -> notificationService.notify(
                        assigneeId,
                        NotificationEntity.TYPE_FULFILLMENT,
                        "Công việc của yêu cầu #" + entity.getId()
                                + " được bù " + request.daysCompensated() + " ngày",
                        decisionRef));
        return new FulfillmentDecisionResponse(
                decision.getId(),
                decision.getServiceRequestId(),
                decision.getAdminId(),
                decision.getDaysCompensated(),
                decision.getReason(),
                decision.getDecidedAt(),
                decision.getCreatedAt(),
                newEndAt);
    }

    private ServiceRequestEntity getAccessibleRequest(
            AccessContext context,
            Long serviceRequestId) {
        ServiceRequestEntity request = serviceRequestRepository.findById(
                serviceRequestId)
                .orElseThrow(() -> notFound("Không tìm thấy Service Request."));
        if (context.admin()) {
            return request;
        }
        if (context.customer()
                && request.getCustomerId().equals(context.userId())) {
            return request;
        }
        if (context.employee()
                && isCurrentAssignee(request.getId(), context.userId())) {
            return request;
        }
        throw notFound("Không tìm thấy Service Request.");
    }

    private boolean isCurrentAssignee(Long serviceRequestId, Long userId) {
        return taskRepository.findByServiceRequest_Id(serviceRequestId)
                .map(task -> task.getCurrentAssignee() != null
                        && task.getCurrentAssignee().getId().equals(userId))
                .orElse(false);
    }

    private void requireCurrentAssignee(
            ServiceRequestEntity request,
            Long userId) {
        if (!isCurrentAssignee(request.getId(), userId)) {
            throw conflict("FULFILLMENT_NOT_ALLOWED");
        }
    }

    private void requireInProgress(ServiceRequestEntity request) {
        if (!ServiceRequestEntity.STATUS_IN_PROGRESS.equals(request.getStatus())) {
            throw conflict("FULFILLMENT_NOT_ALLOWED");
        }
    }

    private List<FulfillmentEntryResponse> buildTimeline(
            ServiceRequestEntity request) {
        Map<LocalDate, DailyFulfillmentEntity> rowsByDate = fulfillmentRepository
                .findByServiceRequest_IdOrderByServiceDateAsc(request.getId())
                .stream()
                .collect(Collectors.toMap(
                        DailyFulfillmentEntity::getServiceDate,
                        Function.identity()));
        LocalDateTime now = nowInApplicationZone();
        return periodCalculator.computePeriods(request.getStartAt(), request.getEndAt())
                .stream()
                .map(period -> toEntryResponse(
                        rowsByDate.get(period.serviceDate()),
                        request.getId(),
                        period,
                        now))
                .toList();
    }

    private FulfillmentEntryResponse toEntryResponse(
            DailyFulfillmentEntity entity,
            Long serviceRequestId,
            FulfillmentPeriodCalculator.Period period,
            LocalDateTime now) {
        if (entity == null) {
            return pendingEntry(serviceRequestId, period, now);
        }
        return new FulfillmentEntryResponse(
                entity.getId(),
                entity.getServiceRequestId(),
                entity.getServiceDate(),
                period.start(),
                period.end(),
                entity.getStatus(),
                entity.getResult(),
                entity.getFilledBy() == null ? null : entity.getFilledBy().getId(),
                displayName(entity.getFilledBy()),
                entity.getUpdatedBy() == null ? null : entity.getUpdatedBy().getId(),
                displayName(entity.getUpdatedBy()),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                requiresReview(entity.getStatus(), period.end(), now));
    }

    private FulfillmentEntryResponse pendingEntry(
            Long serviceRequestId,
            FulfillmentPeriodCalculator.Period period,
            LocalDateTime now) {
        return new FulfillmentEntryResponse(
                null,
                serviceRequestId,
                period.serviceDate(),
                period.start(),
                period.end(),
                DailyFulfillmentEntity.STATUS_PENDING,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                requiresReview(
                        DailyFulfillmentEntity.STATUS_PENDING,
                        period.end(),
                        now));
    }

    private boolean requiresReview(String status, LocalDateTime periodEnd, LocalDateTime now) {
        return !DailyFulfillmentEntity.STATUS_DONE.equals(status)
                && !periodEnd.isAfter(now);
    }

    private String displayName(UserEntity user) {
        return user == null ? null : user.getDisplayName();
    }

    private String normalizeResult(String result) {
        return result == null || result.isBlank() ? null : result.trim();
    }

    private LocalDateTime nowInApplicationZone() {
        LocalDateTime now = LocalDateTime.now(APPLICATION_ZONE);
        return now.withNano((now.getNano() / 1_000) * 1_000);
    }

    private ResponseStatusException notFound(String detail) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, detail);
    }

    private ResponseStatusException conflict(String code) {
        return new ResponseStatusException(HttpStatus.CONFLICT, code);
    }

    private ResponseStatusException badRequest(String code) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, code);
    }

    private ResponseStatusException forbidden() {
        return new ResponseStatusException(
                HttpStatus.FORBIDDEN, "Không có quyền truy cập.");
    }
}

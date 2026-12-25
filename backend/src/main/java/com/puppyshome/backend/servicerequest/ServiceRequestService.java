package com.puppyshome.backend.servicerequest;

import com.puppyshome.backend.auth.AccessContext;
import com.puppyshome.backend.auth.AccessContextResolver;
import com.puppyshome.backend.auth.RoleEntity;
import com.puppyshome.backend.auth.UserEntity;
import com.puppyshome.backend.auth.UserRepository;
import com.puppyshome.backend.audit.AuditService;
import com.puppyshome.backend.notification.NotificationEntity;
import com.puppyshome.backend.notification.NotificationService;
import com.puppyshome.backend.gameaccount.GameAccountEntity;
import com.puppyshome.backend.gameaccount.GameAccountRepository;
import com.puppyshome.backend.service.ServiceEntity;
import com.puppyshome.backend.service.ServiceRepository;
import com.puppyshome.backend.servicerequest.dto.ServiceRequestCreateRequest;
import com.puppyshome.backend.servicerequest.dto.ServiceRequestResponse;
import com.puppyshome.backend.servicerequest.dto.ServiceRequestStatusRequest;
import com.puppyshome.backend.task.TaskService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

@Service
public class ServiceRequestService {

    private static final String PUBLISHED_STATUS = "PUBLISHED";
    private static final int DEFAULT_DURATION_DAYS = 30;
    private static final ZoneId APPLICATION_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ServiceRequestRepository serviceRequestRepository;
    private final UserRepository userRepository;
    private final GameAccountRepository gameAccountRepository;
    private final ServiceRepository serviceRepository;
    private final AccessContextResolver accessContextResolver;
    private final TaskService taskService;
    private final AuditService auditService;
    private final NotificationService notificationService;

    @PersistenceContext
    private EntityManager entityManager;

    public ServiceRequestService(
            ServiceRequestRepository serviceRequestRepository,
            UserRepository userRepository,
            GameAccountRepository gameAccountRepository,
            ServiceRepository serviceRepository,
            AccessContextResolver accessContextResolver,
            TaskService taskService,
            AuditService auditService,
            NotificationService notificationService) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.userRepository = userRepository;
        this.gameAccountRepository = gameAccountRepository;
        this.serviceRepository = serviceRepository;
        this.accessContextResolver = accessContextResolver;
        this.taskService = taskService;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<ServiceRequestResponse> getServiceRequests(
            Authentication authentication) {
        AccessContext context = accessContextResolver.resolve(authentication);
        List<ServiceRequestEntity> requests = context.admin()
                ? serviceRequestRepository.findAllByOrderByIdAsc()
                : serviceRequestRepository
                        .findAllByCustomer_IdOrderByIdAsc(context.userId());
        return requests.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ServiceRequestResponse getServiceRequest(
            Authentication authentication,
            Long id) {
        return toResponse(getRequiredAccessibleRequest(authentication, id));
    }

    @Transactional
    public ServiceRequestResponse createServiceRequest(
            Authentication authentication,
            ServiceRequestCreateRequest request) {
        AccessContext context = accessContextResolver.resolve(authentication);
        UserEntity customer = userRepository
                .findById(context.userId())
                .orElseThrow(() -> notFound("Không tìm thấy Customer."));

        GameAccountEntity account = gameAccountRepository
                .findById(request.gameAccountId())
                .orElseThrow(() -> notFound("Không tìm thấy Game Account."));
        if (!account.getCustomerId().equals(customer.getId())) {
            throw notFound("Không tìm thấy Game Account.");
        }
        if (!GameAccountEntity.STATUS_ACTIVE.equals(account.getStatus())) {
            throw conflict("ACCOUNT_NOT_ACTIVE");
        }

        ServiceEntity service = serviceRepository.findById(request.serviceId())
                .orElseThrow(() -> notFound("Không tìm thấy Service."));
        if (!PUBLISHED_STATUS.equals(service.getStatus())) {
            throw conflict("SERVICE_NOT_AVAILABLE");
        }
        if (service.getPriceAmount() == null) {
            throw conflict("PRICE_NOT_AVAILABLE");
        }

        LocalDateTime startAt = nowInApplicationZone();
        ServiceRequestEntity entity = new ServiceRequestEntity(
                customer,
                account,
                service,
                service.getPriceAmount(),
                service.getPriceCurrency() == null
                        ? "VND"
                        : service.getPriceCurrency(),
                service.getPriceUnit() == null ? "" : service.getPriceUnit(),
                request.requestedStartAt(),
                normalizeNotes(request.notes()),
                startAt,
                DEFAULT_DURATION_DAYS);

        serviceRequestRepository.saveAndFlush(entity);
        entityManager.refresh(entity);
        auditService.record(
                "SERVICE_REQUEST_CREATE",
                "SERVICE_REQUEST",
                entity.getId(),
                null,
                Map.of(
                        "status", entity.getStatus(),
                        "serviceId", entity.getServiceId(),
                        "customerId", entity.getCustomerId()),
                null);
        notificationService.notifyRole(
                RoleEntity.CODE_ADMIN,
                NotificationEntity.TYPE_REQUEST,
                "Yêu cầu dịch vụ mới #" + entity.getId(),
                "service-request:" + entity.getId());
        return toResponse(entity);
    }

    @Transactional
    public ServiceRequestResponse cancelServiceRequest(
            Authentication authentication,
            Long id) {
        ServiceRequestEntity request = getRequiredAccessibleRequest(authentication, id);
        if (!ServiceRequestEntity.STATUS_NEW.equals(request.getStatus())) {
            throw conflict("INVALID_STATUS_TRANSITION");
        }
        String previousStatus = request.getStatus();
        request.updateStatus(
                ServiceRequestEntity.STATUS_CANCELLED,
                "CUSTOMER",
                request.getCustomerId());
        serviceRequestRepository.saveAndFlush(request);
        entityManager.refresh(request);
        auditService.record(
                "SERVICE_REQUEST_CANCEL",
                "SERVICE_REQUEST",
                request.getId(),
                Map.of("status", previousStatus),
                Map.of("status", request.getStatus()),
                null);
        notificationService.notifyRole(
                RoleEntity.CODE_ADMIN,
                NotificationEntity.TYPE_REQUEST,
                "Yêu cầu dịch vụ #" + request.getId() + " đã bị hủy",
                "service-request:" + request.getId());
        return toResponse(request);
    }

    @Transactional
    public ServiceRequestResponse updateServiceRequestStatus(
            Authentication authentication,
            Long id,
            ServiceRequestStatusRequest statusRequest) {
        ServiceRequestEntity request = serviceRequestRepository.findById(id)
                .orElseThrow(() -> notFound(
                        "Không tìm thấy Service Request."));

        if (!isAllowedTransition(request.getStatus(), statusRequest.status())) {
            throw conflict("INVALID_STATUS_TRANSITION");
        }

        String previousStatus = request.getStatus();
        Long actorId = userRepository
                .findByLoginIdentifier(authentication.getName())
                .orElseThrow(() -> notFound("Không tìm thấy người dùng."))
                .getId();
        request.updateStatus(statusRequest.status(), "ADMIN", actorId);
        serviceRequestRepository.saveAndFlush(request);
        entityManager.refresh(request);
        taskService.syncFromServiceRequest(request);
        auditService.record(
                "SERVICE_REQUEST_STATUS",
                "SERVICE_REQUEST",
                request.getId(),
                Map.of("status", previousStatus),
                Map.of("status", request.getStatus()),
                null);
        notificationService.notify(
                request.getCustomerId(),
                NotificationEntity.TYPE_REQUEST,
                "Yêu cầu dịch vụ #" + request.getId()
                        + " chuyển sang " + serviceRequestStatusLabel(
                                request.getStatus()),
                "service-request:" + request.getId());
        return toResponse(request);
    }

    private ServiceRequestEntity getRequiredAccessibleRequest(
            Authentication authentication,
            Long id) {
        ServiceRequestEntity request = serviceRequestRepository.findById(id)
                .orElseThrow(() -> notFound(
                        "Không tìm thấy Service Request."));
        AccessContext context = accessContextResolver.resolve(authentication);
        if (!context.admin()
                && !request.getCustomerId().equals(context.userId())) {
            throw notFound("Không tìm thấy Service Request.");
        }
        return request;
    }

    private boolean isAllowedTransition(String currentStatus, String nextStatus) {
        return (ServiceRequestEntity.STATUS_NEW.equals(currentStatus)
                && (ServiceRequestEntity.STATUS_IN_PROGRESS.equals(nextStatus)
                        || ServiceRequestEntity.STATUS_CANCELLED.equals(nextStatus)))
                || (ServiceRequestEntity.STATUS_IN_PROGRESS.equals(currentStatus)
                        && (ServiceRequestEntity.STATUS_DONE.equals(nextStatus)
                                || ServiceRequestEntity.STATUS_CANCELLED.equals(nextStatus)));
    }

    private String serviceRequestStatusLabel(String status) {
        return switch (status) {
            case ServiceRequestEntity.STATUS_NEW -> "mới";
            case ServiceRequestEntity.STATUS_IN_PROGRESS -> "đang xử lý";
            case ServiceRequestEntity.STATUS_DONE -> "hoàn thành";
            case ServiceRequestEntity.STATUS_CANCELLED -> "đã hủy";
            default -> status;
        };
    }

    private LocalDateTime nowInApplicationZone() {
        LocalDateTime now = LocalDateTime.now(APPLICATION_ZONE);
        return now.withNano((now.getNano() / 1_000) * 1_000);
    }

    private String normalizeNotes(String notes) {
        return notes == null || notes.isBlank() ? null : notes.trim();
    }

    private ResponseStatusException notFound(String detail) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, detail);
    }

    private ResponseStatusException conflict(String code) {
        return new ResponseStatusException(HttpStatus.CONFLICT, code);
    }

    private ServiceRequestResponse toResponse(ServiceRequestEntity request) {
        return new ServiceRequestResponse(
                request.getId(),
                request.getCustomerId(),
                request.getCustomer().getDisplayName(),
                request.getGameAccountId(),
                request.getGameAccount().getName(),
                request.getServiceId(),
                request.getSnapshotServiceName(),
                request.getSnapshotPriceAmount(),
                request.getSnapshotCurrency(),
                request.getSnapshotPriceUnit(),
                request.getStatus(),
                request.getRequestedStartAt(),
                request.getStartAt(),
                request.getEndAt(),
                request.getDurationDays(),
                request.getNotes(),
                request.getCreatedAt(),
                request.getUpdatedAt());
    }
}

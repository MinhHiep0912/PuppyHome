package com.puppyshome.backend.complaint;

import com.puppyshome.backend.auth.AccessContext;
import com.puppyshome.backend.auth.AccessContextResolver;
import com.puppyshome.backend.auth.RoleEntity;
import com.puppyshome.backend.auth.UserEntity;
import com.puppyshome.backend.auth.UserRepository;
import com.puppyshome.backend.audit.AuditService;
import com.puppyshome.backend.notification.NotificationEntity;
import com.puppyshome.backend.notification.NotificationService;
import com.puppyshome.backend.complaint.dto.ComplaintCreateRequest;
import com.puppyshome.backend.complaint.dto.ComplaintDecisionRequest;
import com.puppyshome.backend.complaint.dto.ComplaintDetailResponse;
import com.puppyshome.backend.complaint.dto.ComplaintEvidenceLinkRequest;
import com.puppyshome.backend.complaint.dto.ComplaintEvidenceResponse;
import com.puppyshome.backend.complaint.dto.ComplaintMessageRequest;
import com.puppyshome.backend.complaint.dto.ComplaintMessageResponse;
import com.puppyshome.backend.complaint.dto.ComplaintResponse;
import com.puppyshome.backend.complaint.dto.ComplaintStatusRequest;
import com.puppyshome.backend.fulfillment.FulfillmentPeriodCalculator;
import com.puppyshome.backend.servicerequest.ServiceRequestEntity;
import com.puppyshome.backend.servicerequest.ServiceRequestRepository;
import com.puppyshome.backend.task.TaskAssignmentHistoryRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class ComplaintService {

    private static final ZoneId APPLICATION_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ComplaintRepository complaintRepository;
    private final ComplaintEvidenceRepository evidenceRepository;
    private final ComplaintMessageRepository messageRepository;
    private final ComplaintResolutionRepository resolutionRepository;
    private final ServiceRequestRepository serviceRequestRepository;
    private final UserRepository userRepository;
    private final TaskAssignmentHistoryRepository assignmentHistoryRepository;
    private final AccessContextResolver accessContextResolver;
    private final FulfillmentPeriodCalculator periodCalculator;
    private final ComplaintImageStorage imageStorage;
    private final AuditService auditService;
    private final NotificationService notificationService;

    @PersistenceContext
    private EntityManager entityManager;

    public ComplaintService(
            ComplaintRepository complaintRepository,
            ComplaintEvidenceRepository evidenceRepository,
            ComplaintMessageRepository messageRepository,
            ComplaintResolutionRepository resolutionRepository,
            ServiceRequestRepository serviceRequestRepository,
            UserRepository userRepository,
            TaskAssignmentHistoryRepository assignmentHistoryRepository,
            AccessContextResolver accessContextResolver,
            FulfillmentPeriodCalculator periodCalculator,
            ComplaintImageStorage imageStorage,
            AuditService auditService,
            NotificationService notificationService) {
        this.complaintRepository = complaintRepository;
        this.evidenceRepository = evidenceRepository;
        this.messageRepository = messageRepository;
        this.resolutionRepository = resolutionRepository;
        this.serviceRequestRepository = serviceRequestRepository;
        this.userRepository = userRepository;
        this.assignmentHistoryRepository = assignmentHistoryRepository;
        this.accessContextResolver = accessContextResolver;
        this.periodCalculator = periodCalculator;
        this.imageStorage = imageStorage;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Transactional
    public ComplaintResponse createComplaint(
            Authentication authentication,
            Long serviceRequestId,
            ComplaintCreateRequest request) {
        AccessContext context = accessContextResolver.resolve(authentication);
        if (!context.customer()) {
            throw forbidden();
        }

        ServiceRequestEntity serviceRequest = serviceRequestRepository
                .findByIdForUpdate(serviceRequestId)
                .orElseThrow(() -> notFound("Không tìm thấy Service Request."));
        if (!serviceRequest.getCustomerId().equals(context.userId())) {
            throw notFound("Không tìm thấy Service Request.");
        }
        if (!ServiceRequestEntity.STATUS_IN_PROGRESS.equals(serviceRequest.getStatus())) {
            throw conflict("COMPLAINT_NOT_ALLOWED");
        }
        boolean validDate = periodCalculator
                .computePeriods(serviceRequest.getStartAt(), serviceRequest.getEndAt())
                .stream()
                .anyMatch(period -> period.serviceDate().equals(request.relatedDate()));
        if (!validDate) {
            throw conflict("COMPLAINT_NOT_ALLOWED");
        }

        UserEntity customer = getActor(context);
        ComplaintEntity complaint = complaintRepository.saveAndFlush(
                new ComplaintEntity(
                        serviceRequest,
                        customer,
                        request.relatedDate(),
                        request.content().trim()));
        entityManager.refresh(complaint);
        auditService.record(
                "COMPLAINT_CREATE",
                "COMPLAINT",
                complaint.getId(),
                null,
                Map.of(
                        "serviceRequestId", complaint.getServiceRequestId(),
                        "customerId", complaint.getCustomerId(),
                        "status", complaint.getStatus()),
                null);
        notificationService.notifyRole(
                RoleEntity.CODE_ADMIN,
                NotificationEntity.TYPE_COMPLAINT,
                "Khiếu nại mới #" + complaint.getId(),
                "complaint:" + complaint.getId());
        return toResponse(complaint);
    }

    @Transactional(readOnly = true)
    public List<ComplaintResponse> getComplaints(Authentication authentication) {
        AccessContext context = accessContextResolver.resolve(authentication);
        if (context.admin()) {
            return complaintRepository.findAllByOrderByIdDesc()
                    .stream().map(this::toResponse).toList();
        }
        if (context.customer()) {
            return complaintRepository
                    .findAllByCustomer_IdOrderByIdDesc(context.userId())
                    .stream().map(this::toResponse).toList();
        }
        if (context.employee()) {
            return complaintRepository.findAllByOrderByIdDesc()
                    .stream()
                    .filter(complaint -> hasAssignmentHistory(
                            complaint.getServiceRequestId(), context.userId()))
                    .map(this::toResponse)
                    .toList();
        }
        throw forbidden();
    }

    @Transactional(readOnly = true)
    public ComplaintDetailResponse getComplaint(
            Authentication authentication,
            Long complaintId) {
        AccessContext context = accessContextResolver.resolve(authentication);
        ComplaintEntity complaint = getAccessibleComplaint(context, complaintId);
        return toDetail(complaint, context.admin());
    }

    @Transactional(readOnly = true)
    public List<ComplaintEvidenceResponse> getEvidence(
            Authentication authentication,
            Long complaintId) {
        AccessContext context = accessContextResolver.resolve(authentication);
        ComplaintEntity complaint = getAccessibleComplaint(context, complaintId);
        return evidenceFor(complaint, context.admin());
    }

    @Transactional(readOnly = true)
    public List<ComplaintMessageResponse> getMessages(
            Authentication authentication,
            Long complaintId) {
        AccessContext context = accessContextResolver.resolve(authentication);
        ComplaintEntity complaint = getAccessibleComplaint(context, complaintId);
        return messagesFor(complaint);
    }

    @Transactional(readOnly = true)
    public DownloadableEvidence getEvidenceContent(
            Authentication authentication,
            Long complaintId,
            Long evidenceId) {
        AccessContext context = accessContextResolver.resolve(authentication);
        ComplaintEntity complaint = getAccessibleComplaint(context, complaintId);
        ComplaintEvidenceEntity evidence = findEvidence(complaint, evidenceId);
        if (evidence.getDeletedAt() != null) {
            throw conflict("EVIDENCE_DELETED");
        }
        if (!ComplaintEvidenceEntity.TYPE_IMAGE.equals(evidence.getType())) {
            throw notFound("Không tìm thấy evidence image.");
        }
        Resource resource = imageStorage.load(evidence.getStorageKey());
        return new DownloadableEvidence(evidence.getMimeType(), resource);
    }

    @Transactional
    public ComplaintEvidenceResponse addImageEvidence(
            Authentication authentication,
            Long complaintId,
            MultipartFile file,
            String note) {
        AccessContext context = accessContextResolver.resolve(authentication);
        ComplaintEntity complaint = getAccessibleComplaintForUpdate(context, complaintId);
        requireMutable(complaint);
        validateNote(note);
        UserEntity actor = getActor(context);
        ComplaintImageStorage.StoredImage stored = imageStorage.store(file);
        ComplaintEvidenceEntity evidence = ComplaintEvidenceEntity.image(
                complaint,
                actor,
                stored.storageKey(),
                stored.mimeType(),
                stored.sizeBytes(),
                normalizeOptional(note));
        try {
            evidence = evidenceRepository.saveAndFlush(evidence);
            entityManager.refresh(evidence);
            return toEvidenceResponse(evidence);
        } catch (RuntimeException exception) {
            try {
                imageStorage.delete(stored.storageKey());
            } catch (RuntimeException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
                throw new ComplaintStorageException(
                        "Không thể hoàn tất lưu evidence image.", exception);
            }
            throw exception;
        }
    }

    @Transactional
    public ComplaintEvidenceResponse addLinkEvidence(
            Authentication authentication,
            Long complaintId,
            ComplaintEvidenceLinkRequest request) {
        AccessContext context = accessContextResolver.resolve(authentication);
        ComplaintEntity complaint = getAccessibleComplaintForUpdate(context, complaintId);
        requireMutable(complaint);
        validateLink(request.url());
        validateNote(request.note());
        ComplaintEvidenceEntity evidence = evidenceRepository.saveAndFlush(
                ComplaintEvidenceEntity.link(
                        complaint,
                        getActor(context),
                        request.url().trim(),
                        normalizeOptional(request.note())));
        entityManager.refresh(evidence);
        return toEvidenceResponse(evidence);
    }

    @Transactional
    public void deleteEvidence(
            Authentication authentication,
            Long complaintId,
            Long evidenceId) {
        AccessContext context = accessContextResolver.resolve(authentication);
        if (!context.admin()) {
            throw forbidden();
        }
        ComplaintEntity complaint = getComplaintForUpdate(complaintId);
        ComplaintEvidenceEntity evidence = findEvidence(complaint, evidenceId);
        if (!ComplaintEvidenceEntity.TYPE_IMAGE.equals(evidence.getType())) {
            throw notFound("Không tìm thấy evidence image.");
        }
        if (evidence.getDeletedAt() != null) {
            throw conflict("EVIDENCE_DELETED");
        }

        evidence.markDeleted(getActor(context), nowInApplicationZone());
        evidenceRepository.saveAndFlush(evidence);
        imageStorage.delete(evidence.getStorageKey());
        auditService.record(
                "COMPLAINT_EVIDENCE_DELETE",
                "COMPLAINT_EVIDENCE",
                evidenceId,
                Map.of("complaintId", complaint.getId(), "deleted", false),
                Map.of("complaintId", complaint.getId(), "deleted", true),
                null);
    }

    @Transactional
    public ComplaintMessageResponse addMessage(
            Authentication authentication,
            Long complaintId,
            ComplaintMessageRequest request) {
        AccessContext context = accessContextResolver.resolve(authentication);
        ComplaintEntity complaint = getAccessibleComplaintForUpdate(context, complaintId);
        requireMutable(complaint);
        boolean requestMoreInfo = Boolean.TRUE.equals(request.requestMoreInfo());
        if (requestMoreInfo && !context.admin()) {
            throw forbidden();
        }
        if (requestMoreInfo
                && !ComplaintEntity.STATUS_REVIEWING.equals(complaint.getStatus())) {
            throw conflict("COMPLAINT_NOT_ALLOWED");
        }

        String kind = requestMoreInfo
                ? ComplaintMessageEntity.KIND_INFO_REQUEST
                : ComplaintMessageEntity.KIND_MESSAGE;
        ComplaintMessageEntity message = messageRepository.saveAndFlush(
                new ComplaintMessageEntity(
                        complaint, getActor(context), kind, request.content().trim()));
        if (requestMoreInfo) {
            complaint.updateStatus(ComplaintEntity.STATUS_WAITING_CUSTOMER);
        } else if (context.customer()
                && ComplaintEntity.STATUS_WAITING_CUSTOMER.equals(complaint.getStatus())) {
            complaint.updateStatus(ComplaintEntity.STATUS_REVIEWING);
        }
        complaintRepository.saveAndFlush(complaint);
        entityManager.refresh(message);
        auditService.record(
                "COMPLAINT_MESSAGE",
                "COMPLAINT",
                complaint.getId(),
                null,
                Map.of(
                        "kind", kind,
                        "status", complaint.getStatus()),
                null);
        if (context.customer()) {
            notificationService.notifyRole(
                    RoleEntity.CODE_ADMIN,
                    NotificationEntity.TYPE_COMPLAINT,
                    "Khiếu nại #" + complaint.getId() + " có tin nhắn mới",
                    "complaint:" + complaint.getId());
        } else {
            notificationService.notify(
                    complaint.getCustomerId(),
                    NotificationEntity.TYPE_COMPLAINT,
                    requestMoreInfo
                            ? "Khiếu nại #" + complaint.getId()
                                    + " yêu cầu bổ sung thông tin"
                            : "Khiếu nại #" + complaint.getId()
                                    + " có phản hồi mới",
                    "complaint:" + complaint.getId());
        }
        return toMessageResponse(message);
    }

    @Transactional
    public ComplaintResponse updateStatus(
            Authentication authentication,
            Long complaintId,
            ComplaintStatusRequest request) {
        AccessContext context = accessContextResolver.resolve(authentication);
        if (!context.admin()) {
            throw forbidden();
        }
        ComplaintEntity complaint = getComplaintForUpdate(complaintId);
        if (!ComplaintEntity.STATUS_OPEN.equals(complaint.getStatus())
                || !ComplaintEntity.STATUS_REVIEWING.equals(request.status())) {
            throw conflict("COMPLAINT_NOT_ALLOWED");
        }
        String previousStatus = complaint.getStatus();
        complaint.updateStatus(ComplaintEntity.STATUS_REVIEWING);
        complaintRepository.saveAndFlush(complaint);
        entityManager.refresh(complaint);
        auditService.record(
                "COMPLAINT_STATUS",
                "COMPLAINT",
                complaint.getId(),
                Map.of("status", previousStatus),
                Map.of("status", complaint.getStatus()),
                null);
        notificationService.notify(
                complaint.getCustomerId(),
                NotificationEntity.TYPE_COMPLAINT,
                "Khiếu nại #" + complaint.getId() + " đang được xử lý",
                "complaint:" + complaint.getId());
        return toResponse(complaint);
    }

    @Transactional
    public ComplaintResponse createDecision(
            Authentication authentication,
            Long complaintId,
            ComplaintDecisionRequest request) {
        AccessContext context = accessContextResolver.resolve(authentication);
        if (!context.admin()) {
            throw forbidden();
        }
        ComplaintEntity complaint = getComplaintForUpdate(complaintId);
        if (!ComplaintEntity.STATUS_REVIEWING.equals(complaint.getStatus())
                && !ComplaintEntity.STATUS_WAITING_CUSTOMER.equals(complaint.getStatus())) {
            throw conflict("COMPLAINT_NOT_ALLOWED");
        }
        String reason = normalizeOptional(request.reason());
        if ("REJECT".equals(request.decision()) && reason == null) {
            throw badRequest("VALIDATION_ERROR");
        }

        ComplaintResolutionEntity resolution = new ComplaintResolutionEntity(
                complaint,
                getActor(context),
                request.decision(),
                reason,
                nowInApplicationZone());
        resolutionRepository.saveAndFlush(resolution);
        String previousStatus = complaint.getStatus();
        complaint.updateStatus("ACCEPT".equals(request.decision())
                ? ComplaintEntity.STATUS_RESOLVED
                : ComplaintEntity.STATUS_REJECTED);
        complaintRepository.saveAndFlush(complaint);
        entityManager.refresh(complaint);
        auditService.record(
                "COMPLAINT_DECISION",
                "COMPLAINT",
                complaint.getId(),
                Map.of("status", previousStatus),
                Map.of(
                        "status", complaint.getStatus(),
                        "decision", request.decision()),
                reason);
        notificationService.notify(
                complaint.getCustomerId(),
                NotificationEntity.TYPE_COMPLAINT,
                "Khiếu nại #" + complaint.getId() + ": "
                        + complaintDecisionLabel(request.decision()),
                "complaint:" + complaint.getId());
        return toResponse(complaint);
    }

    private String complaintDecisionLabel(String decision) {
        return "ACCEPT".equals(decision) ? "đã được chấp nhận" : "bị từ chối";
    }

    private ComplaintEntity getAccessibleComplaint(
            AccessContext context,
            Long complaintId) {
        ComplaintEntity complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> notFound("Không tìm thấy complaint."));
        if (canAccess(context, complaint)) {
            return complaint;
        }
        throw notFound("Không tìm thấy complaint.");
    }

    private ComplaintEntity getAccessibleComplaintForUpdate(
            AccessContext context,
            Long complaintId) {
        ComplaintEntity complaint = getComplaintForUpdate(complaintId);
        if (canAccess(context, complaint)) {
            return complaint;
        }
        throw notFound("Không tìm thấy complaint.");
    }

    private ComplaintEntity getComplaintForUpdate(Long complaintId) {
        return complaintRepository.findByIdForUpdate(complaintId)
                .orElseThrow(() -> notFound("Không tìm thấy complaint."));
    }

    private boolean canAccess(AccessContext context, ComplaintEntity complaint) {
        if (context.admin()) {
            return true;
        }
        if (context.customer()) {
            return complaint.getCustomerId().equals(context.userId());
        }
        return context.employee() && hasAssignmentHistory(
                complaint.getServiceRequestId(), context.userId());
    }

    private boolean hasAssignmentHistory(Long serviceRequestId, Long employeeId) {
        return assignmentHistoryRepository
                .existsByTask_ServiceRequest_IdAndToAssignee_Id(
                        serviceRequestId, employeeId);
    }

    private ComplaintEntity requireMutable(ComplaintEntity complaint) {
        if (ComplaintEntity.STATUS_RESOLVED.equals(complaint.getStatus())
                || ComplaintEntity.STATUS_REJECTED.equals(complaint.getStatus())) {
            throw conflict("COMPLAINT_NOT_ALLOWED");
        }
        return complaint;
    }

    private ComplaintEvidenceEntity findEvidence(
            ComplaintEntity complaint,
            Long evidenceId) {
        return evidenceRepository.findByIdAndComplaint_Id(
                evidenceId, complaint.getId())
                .orElseThrow(() -> notFound("Không tìm thấy evidence."));
    }

    private ComplaintDetailResponse toDetail(
            ComplaintEntity complaint,
            boolean includeDeletedEvidence) {
        return new ComplaintDetailResponse(
                toResponse(complaint),
                evidenceFor(complaint, includeDeletedEvidence),
                messagesFor(complaint));
    }

    private List<ComplaintEvidenceResponse> evidenceFor(
            ComplaintEntity complaint,
            boolean includeDeletedEvidence) {
        return evidenceRepository
                .findAllByComplaint_IdOrderByIdAsc(complaint.getId())
                .stream()
                .filter(evidence -> includeDeletedEvidence
                        || evidence.getDeletedAt() == null)
                .map(this::toEvidenceResponse)
                .toList();
    }

    private List<ComplaintMessageResponse> messagesFor(ComplaintEntity complaint) {
        return messageRepository.findAllByComplaint_IdOrderByIdAsc(complaint.getId())
                .stream().map(this::toMessageResponse).toList();
    }

    private ComplaintResponse toResponse(ComplaintEntity complaint) {
        return new ComplaintResponse(
                complaint.getId(),
                complaint.getServiceRequestId(),
                complaint.getCustomerId(),
                complaint.getRelatedDate(),
                complaint.getContent(),
                complaint.getStatus(),
                complaint.getCreatedAt(),
                complaint.getUpdatedAt());
    }

    private ComplaintEvidenceResponse toEvidenceResponse(
            ComplaintEvidenceEntity evidence) {
        return new ComplaintEvidenceResponse(
                evidence.getId(),
                evidence.getComplaintId(),
                evidence.getType(),
                evidence.getUrl(),
                evidence.getMimeType(),
                evidence.getSizeBytes(),
                evidence.getNote(),
                evidence.getUploadedById(),
                evidence.getCreatedAt(),
                evidence.getDeletedAt(),
                evidence.getDeletedById());
    }

    private ComplaintMessageResponse toMessageResponse(
            ComplaintMessageEntity message) {
        return new ComplaintMessageResponse(
                message.getId(),
                message.getComplaintId(),
                message.getSenderId(),
                message.getSenderDisplayName(),
                message.getKind(),
                message.getContent(),
                message.getCreatedAt());
    }

    private UserEntity getActor(AccessContext context) {
        return userRepository.findById(context.userId())
                .orElseThrow(() -> notFound("Không tìm thấy người dùng."));
    }

    private void validateLink(String url) {
        if (url.length() > 1000) {
            throw badRequest("VALIDATION_ERROR");
        }
        try {
            URI uri = new URI(url.trim());
            String scheme = Optional.ofNullable(uri.getScheme())
                    .orElse("")
                    .toLowerCase(Locale.ROOT);
            if ((!scheme.equals("http") && !scheme.equals("https"))
                    || uri.getHost() == null
                    || uri.getHost().isBlank()) {
                throw badRequest("VALIDATION_ERROR");
            }
        } catch (URISyntaxException exception) {
            throw badRequest("VALIDATION_ERROR");
        }
    }

    private void validateNote(String note) {
        if (note != null && note.length() > 500) {
            throw badRequest("VALIDATION_ERROR");
        }
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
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

    public record DownloadableEvidence(String mimeType, Resource resource) {
    }
}

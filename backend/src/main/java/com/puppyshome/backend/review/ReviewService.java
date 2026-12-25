package com.puppyshome.backend.review;

import com.puppyshome.backend.auth.AccessContext;
import com.puppyshome.backend.auth.AccessContextResolver;
import com.puppyshome.backend.auth.UserEntity;
import com.puppyshome.backend.auth.UserRepository;
import com.puppyshome.backend.audit.AuditService;
import com.puppyshome.backend.notification.NotificationEntity;
import com.puppyshome.backend.notification.NotificationService;
import com.puppyshome.backend.review.dto.ReviewCreateRequest;
import com.puppyshome.backend.review.dto.ReviewDetailResponse;
import com.puppyshome.backend.review.dto.ReviewModerationRequest;
import com.puppyshome.backend.review.dto.ReviewModerationResponse;
import com.puppyshome.backend.review.dto.ReviewResponse;
import com.puppyshome.backend.servicerequest.ServiceRequestEntity;
import com.puppyshome.backend.servicerequest.ServiceRequestRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Service
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final ReviewModerationRepository moderationRepository;
    private final ServiceRequestRepository serviceRequestRepository;
    private final UserRepository userRepository;
    private final AccessContextResolver accessContextResolver;
    private final AuditService auditService;
    private final NotificationService notificationService;

    @PersistenceContext
    private EntityManager entityManager;

    public ReviewService(
            ReviewRepository reviewRepository,
            ReviewModerationRepository moderationRepository,
            ServiceRequestRepository serviceRequestRepository,
            UserRepository userRepository,
            AccessContextResolver accessContextResolver,
            AuditService auditService,
            NotificationService notificationService) {
        this.reviewRepository = reviewRepository;
        this.moderationRepository = moderationRepository;
        this.serviceRequestRepository = serviceRequestRepository;
        this.userRepository = userRepository;
        this.accessContextResolver = accessContextResolver;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Transactional
    public ReviewResponse createReview(
            Authentication authentication,
            Long serviceRequestId,
            ReviewCreateRequest request) {
        AccessContext context = accessContextResolver.resolve(authentication);
        if (!context.customer()) {
            throw forbidden("Chỉ Customer mới được gửi review.");
        }
        if (request.rating() == null
                || request.rating() < 1
                || request.rating() > 5) {
            throw validationError();
        }
        String content = normalizeOptional(request.content(), 1000);

        ServiceRequestEntity serviceRequest = serviceRequestRepository
                .findById(serviceRequestId)
                .orElseThrow(() -> notFound("Không tìm thấy Service Request."));
        if (!serviceRequest.getCustomerId().equals(context.userId())) {
            throw notFound("Không tìm thấy Service Request.");
        }
        if (!ServiceRequestEntity.STATUS_DONE.equals(serviceRequest.getStatus())) {
            throw conflict("REVIEW_NOT_ALLOWED");
        }
        if (reviewRepository.existsByUser_IdAndServiceRequest_Id(
                context.userId(), serviceRequestId)) {
            throw conflict("REVIEW_ALREADY_EXISTS");
        }

        UserEntity customer = userRepository.findById(context.userId())
                .orElseThrow(() -> notFound("Không tìm thấy Customer."));
        ReviewEntity review = new ReviewEntity(
                customer, serviceRequest, request.rating(), content);
        try {
            ReviewEntity saved = reviewRepository.saveAndFlush(review);
            entityManager.refresh(saved);
            return toResponse(saved);
        } catch (DataIntegrityViolationException exception) {
            throw conflict("REVIEW_ALREADY_EXISTS");
        }
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> getPublicReviews(Long serviceId) {
        return reviewRepository.findApprovedByServiceId(serviceId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> getMine(Authentication authentication) {
        AccessContext context = accessContextResolver.resolve(authentication);
        if (!context.customer()) {
            throw forbidden("Chỉ Customer mới xem được review của mình.");
        }
        return reviewRepository.findAllByUser_IdOrderByCreatedAtDescIdDesc(
                context.userId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> getAdminReviews(String status) {
        validateAdminStatus(status);
        List<ReviewEntity> reviews = status == null
                ? reviewRepository.findAllByOrderByCreatedAtDescIdDesc()
                : reviewRepository
                        .findAllByModerationStatusOrderByCreatedAtDescIdDesc(status);
        return reviews.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ReviewDetailResponse getAdminDetail(Long id) {
        ReviewEntity review = reviewRepository.findById(id)
                .orElseThrow(() -> notFound("Không tìm thấy review."));
        List<ReviewModerationResponse> history = moderationRepository
                .findAllByReview_IdOrderByCreatedAtAscIdAsc(id)
                .stream()
                .map(this::toModerationResponse)
                .toList();
        return new ReviewDetailResponse(toResponse(review), history);
    }

    @Transactional
    public ReviewDetailResponse moderateReview(
            Authentication authentication,
            Long id,
            ReviewModerationRequest request) {
        if (!ReviewEntity.STATUS_APPROVED.equals(request.status())
                && !ReviewEntity.STATUS_REJECTED.equals(request.status())) {
            throw conflict("REVIEW_INVALID_STATUS_TRANSITION");
        }
        String reason = normalizeOptional(request.reason(), 500);

        UserEntity admin = userRepository
                .findByLoginIdentifier(authentication.getName())
                .orElseThrow(() -> forbidden("Không tìm thấy tài khoản Admin."));
        ReviewEntity review = reviewRepository.findById(id)
                .orElseThrow(() -> notFound("Không tìm thấy review."));
        String previousStatus = review.getModerationStatus();
        boolean reasonChanged = reason != null
                && !reason.equals(findLastReason(id));
        if (!previousStatus.equals(request.status()) || reasonChanged) {
            review.moderate(request.status());
            reviewRepository.saveAndFlush(review);
            moderationRepository.saveAndFlush(new ReviewModerationEntity(
                    review, admin, previousStatus, request.status(), reason));
            entityManager.refresh(review);
            auditService.record(
                    "REVIEW_MODERATION",
                    "REVIEW",
                    review.getId(),
                    Map.of("moderationStatus", previousStatus),
                    Map.of("moderationStatus", review.getModerationStatus()),
                    reason);
            notificationService.notify(
                    review.getUserId(),
                    NotificationEntity.TYPE_SYSTEM,
                    "Đánh giá #" + review.getId() + ": "
                            + (ReviewEntity.STATUS_APPROVED.equals(
                                    review.getModerationStatus())
                                            ? "đã được duyệt"
                                            : "bị từ chối"),
                    "review:" + review.getId());
        }
        return getAdminDetail(id);
    }

    private String findLastReason(Long reviewId) {
        List<ReviewModerationEntity> history = moderationRepository
                .findAllByReview_IdOrderByCreatedAtAscIdAsc(reviewId);
        if (history.isEmpty()) {
            return null;
        }
        return history.get(history.size() - 1).getReason();
    }

    private void validateAdminStatus(String status) {
        if (status != null
                && !ReviewEntity.STATUS_PENDING.equals(status)
                && !ReviewEntity.STATUS_APPROVED.equals(status)
                && !ReviewEntity.STATUS_REJECTED.equals(status)) {
            throw validationError();
        }
    }

    private String normalizeOptional(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw validationError();
        }
        if (trimmed.length() > maxLength) {
            throw validationError();
        }
        return trimmed;
    }

    private ReviewResponse toResponse(ReviewEntity review) {
        return new ReviewResponse(
                review.getId(),
                review.getUserId(),
                review.getCustomerDisplayName(),
                review.getServiceRequestId(),
                review.getServiceId(),
                review.getRating(),
                review.getContent(),
                review.getModerationStatus(),
                review.getCreatedAt(),
                review.getUpdatedAt());
    }

    private ReviewModerationResponse toModerationResponse(
            ReviewModerationEntity moderation) {
        return new ReviewModerationResponse(
                moderation.getId(),
                moderation.getActorId(),
                moderation.getActorDisplayName(),
                moderation.getFromStatus(),
                moderation.getToStatus(),
                moderation.getReason(),
                moderation.getCreatedAt());
    }

    private ResponseStatusException validationError() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    private ResponseStatusException notFound(String detail) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, detail);
    }

    private ResponseStatusException forbidden(String detail) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, detail);
    }

    private ResponseStatusException conflict(String code) {
        return new ResponseStatusException(HttpStatus.CONFLICT, code);
    }
}

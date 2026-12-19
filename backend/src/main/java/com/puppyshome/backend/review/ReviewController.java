package com.puppyshome.backend.review;

import com.puppyshome.backend.review.dto.ReviewCreateRequest;
import com.puppyshome.backend.review.dto.ReviewDetailResponse;
import com.puppyshome.backend.review.dto.ReviewModerationRequest;
import com.puppyshome.backend.review.dto.ReviewResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @PostMapping("/service-requests/{serviceRequestId}/reviews")
    public ResponseEntity<ReviewResponse> createReview(
            Authentication authentication,
            @PathVariable Long serviceRequestId,
            @Valid @RequestBody ReviewCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                reviewService.createReview(
                        authentication, serviceRequestId, request));
    }

    @GetMapping("/services/{serviceId}/reviews")
    public ResponseEntity<List<ReviewResponse>> getPublicReviews(
            @PathVariable Long serviceId) {
        return ResponseEntity.ok(reviewService.getPublicReviews(serviceId));
    }

    @GetMapping("/reviews/mine")
    public ResponseEntity<List<ReviewResponse>> getMine(
            Authentication authentication) {
        return ResponseEntity.ok(reviewService.getMine(authentication));
    }

    @GetMapping("/admin/reviews")
    public ResponseEntity<List<ReviewResponse>> getAdminReviews(
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(reviewService.getAdminReviews(status));
    }

    @GetMapping("/admin/reviews/{id}")
    public ResponseEntity<ReviewDetailResponse> getAdminDetail(
            @PathVariable Long id) {
        return ResponseEntity.ok(reviewService.getAdminDetail(id));
    }

    @PatchMapping("/admin/reviews/{id}/moderation")
    public ResponseEntity<ReviewDetailResponse> moderateReview(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody ReviewModerationRequest request) {
        return ResponseEntity.ok(reviewService.moderateReview(
                authentication, id, request));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(
            MethodArgumentNotValidException exception) {
        String detail = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .map(FieldError::getDefaultMessage)
                .orElse("Dữ liệu review không hợp lệ.");
        return problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", detail);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleInvalidInput(
            HttpMessageNotReadableException exception) {
        return problem(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                "Dữ liệu review không hợp lệ.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> handleResponseStatus(
            ResponseStatusException exception) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        String reason = exception.getReason();
        String title = reason != null
                && (reason.contains("_") || "VALIDATION_ERROR".equals(reason))
                        ? reason
                        : status.getReasonPhrase();
        return problem(status, title, reason);
    }

    private ResponseEntity<ProblemDetail> problem(
            HttpStatus status,
            String title,
            String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return ResponseEntity.status(status).body(problem);
    }
}

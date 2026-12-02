package com.puppyshome.backend.fulfillment;

import com.puppyshome.backend.fulfillment.dto.FulfillmentDecisionRequest;
import com.puppyshome.backend.fulfillment.dto.FulfillmentDecisionResponse;
import com.puppyshome.backend.fulfillment.dto.FulfillmentEntryResponse;
import com.puppyshome.backend.fulfillment.dto.FulfillmentUpsertRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/service-requests/{serviceRequestId}")
public class FulfillmentController {

    private final FulfillmentService fulfillmentService;

    public FulfillmentController(FulfillmentService fulfillmentService) {
        this.fulfillmentService = fulfillmentService;
    }

    @GetMapping("/fulfillments")
    public ResponseEntity<List<FulfillmentEntryResponse>> getFulfillments(
            Authentication authentication,
            @PathVariable Long serviceRequestId) {
        return ResponseEntity.ok(
                fulfillmentService.getFulfillments(
                        authentication, serviceRequestId));
    }

    @PostMapping("/fulfillments")
    public ResponseEntity<FulfillmentEntryResponse> upsertFulfillment(
            Authentication authentication,
            @PathVariable Long serviceRequestId,
            @Valid @RequestBody FulfillmentUpsertRequest request) {
        return ResponseEntity.ok(
                fulfillmentService.upsertFulfillment(
                        authentication, serviceRequestId, request));
    }

    @PostMapping("/fulfillment-decisions")
    public ResponseEntity<FulfillmentDecisionResponse> createDecision(
            Authentication authentication,
            @PathVariable Long serviceRequestId,
            @Valid @RequestBody FulfillmentDecisionRequest request) {
        return ResponseEntity.ok(
                fulfillmentService.createDecision(
                        authentication, serviceRequestId, request));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(
            MethodArgumentNotValidException exception) {
        String detail = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .map(FieldError::getDefaultMessage)
                .orElse("Dữ liệu fulfillment không hợp lệ.");

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                detail);
        problem.setTitle("VALIDATION_ERROR");
        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleUnreadableRequest(
            HttpMessageNotReadableException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Dữ liệu fulfillment không hợp lệ.");
        problem.setTitle("VALIDATION_ERROR");
        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> handleResponseStatus(
            ResponseStatusException exception) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        String detail = exception.getReason();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        if ("FULFILLMENT_NOT_ALLOWED".equals(detail)
                || "VALIDATION_ERROR".equals(detail)) {
            problem.setTitle(detail);
        } else {
            problem.setTitle(status.getReasonPhrase());
        }
        return ResponseEntity.status(status).body(problem);
    }
}

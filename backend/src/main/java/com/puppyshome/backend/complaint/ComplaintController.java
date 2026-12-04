package com.puppyshome.backend.complaint;

import com.puppyshome.backend.complaint.dto.ComplaintCreateRequest;
import com.puppyshome.backend.complaint.dto.ComplaintDecisionRequest;
import com.puppyshome.backend.complaint.dto.ComplaintDetailResponse;
import com.puppyshome.backend.complaint.dto.ComplaintEvidenceLinkRequest;
import com.puppyshome.backend.complaint.dto.ComplaintEvidenceResponse;
import com.puppyshome.backend.complaint.dto.ComplaintMessageRequest;
import com.puppyshome.backend.complaint.dto.ComplaintMessageResponse;
import com.puppyshome.backend.complaint.dto.ComplaintResponse;
import com.puppyshome.backend.complaint.dto.ComplaintStatusRequest;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ComplaintController {

    private final ComplaintService complaintService;

    public ComplaintController(ComplaintService complaintService) {
        this.complaintService = complaintService;
    }

    @PostMapping("/service-requests/{serviceRequestId}/complaints")
    public ResponseEntity<ComplaintResponse> createComplaint(
            Authentication authentication,
            @PathVariable Long serviceRequestId,
            @Valid @RequestBody ComplaintCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                complaintService.createComplaint(
                        authentication, serviceRequestId, request));
    }

    @GetMapping("/complaints")
    public ResponseEntity<List<ComplaintResponse>> getComplaints(
            Authentication authentication) {
        return ResponseEntity.ok(complaintService.getComplaints(authentication));
    }

    @GetMapping("/complaints/{complaintId}")
    public ResponseEntity<ComplaintDetailResponse> getComplaint(
            Authentication authentication,
            @PathVariable Long complaintId) {
        return ResponseEntity.ok(
                complaintService.getComplaint(authentication, complaintId));
    }

    @GetMapping("/complaints/{complaintId}/evidence")
    public ResponseEntity<List<ComplaintEvidenceResponse>> getEvidence(
            Authentication authentication,
            @PathVariable Long complaintId) {
        return ResponseEntity.ok(
                complaintService.getEvidence(authentication, complaintId));
    }

    @GetMapping("/complaints/{complaintId}/evidence/{evidenceId}/content")
    public ResponseEntity<Resource> getEvidenceContent(
            Authentication authentication,
            @PathVariable Long complaintId,
            @PathVariable Long evidenceId) {
        ComplaintService.DownloadableEvidence evidence =
                complaintService.getEvidenceContent(
                        authentication, complaintId, evidenceId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(evidence.mimeType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(evidence.resource());
    }

    @PostMapping(
            value = "/complaints/{complaintId}/evidence",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ComplaintEvidenceResponse> addImageEvidence(
            Authentication authentication,
            @PathVariable Long complaintId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String note) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                complaintService.addImageEvidence(
                        authentication, complaintId, file, note));
    }

    @PostMapping(
            value = "/complaints/{complaintId}/evidence",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ComplaintEvidenceResponse> addLinkEvidence(
            Authentication authentication,
            @PathVariable Long complaintId,
            @Valid @RequestBody ComplaintEvidenceLinkRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                complaintService.addLinkEvidence(
                        authentication, complaintId, request));
    }

    @DeleteMapping("/complaints/{complaintId}/evidence/{evidenceId}")
    public ResponseEntity<Void> deleteEvidence(
            Authentication authentication,
            @PathVariable Long complaintId,
            @PathVariable Long evidenceId) {
        complaintService.deleteEvidence(authentication, complaintId, evidenceId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/complaints/{complaintId}/messages")
    public ResponseEntity<List<ComplaintMessageResponse>> getMessages(
            Authentication authentication,
            @PathVariable Long complaintId) {
        return ResponseEntity.ok(
                complaintService.getMessages(authentication, complaintId));
    }

    @PostMapping("/complaints/{complaintId}/messages")
    public ResponseEntity<ComplaintMessageResponse> addMessage(
            Authentication authentication,
            @PathVariable Long complaintId,
            @Valid @RequestBody ComplaintMessageRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                complaintService.addMessage(authentication, complaintId, request));
    }

    @PatchMapping("/admin/complaints/{complaintId}/status")
    public ResponseEntity<ComplaintResponse> updateStatus(
            Authentication authentication,
            @PathVariable Long complaintId,
            @Valid @RequestBody ComplaintStatusRequest request) {
        return ResponseEntity.ok(
                complaintService.updateStatus(
                        authentication, complaintId, request));
    }

    @PostMapping("/complaints/{complaintId}/decisions")
    public ResponseEntity<ComplaintResponse> createDecision(
            Authentication authentication,
            @PathVariable Long complaintId,
            @Valid @RequestBody ComplaintDecisionRequest request) {
        return ResponseEntity.ok(
                complaintService.createDecision(
                        authentication, complaintId, request));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(
            MethodArgumentNotValidException exception) {
        String detail = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .map(FieldError::getDefaultMessage)
                .orElse("Dữ liệu complaint không hợp lệ.");
        return problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", detail);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            ComplaintInputException.class,
            MaxUploadSizeExceededException.class
    })
    public ResponseEntity<ProblemDetail> handleInvalidInput(Exception exception) {
        return problem(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                "Dữ liệu complaint không hợp lệ.");
    }

    @ExceptionHandler(ComplaintStorageException.class)
    public ResponseEntity<ProblemDetail> handleStorageFailure(
            ComplaintStorageException exception) {
        return problem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "STORAGE_FAILURE",
                exception.getMessage());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> handleResponseStatus(
            ResponseStatusException exception) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        String detail = exception.getReason();
        String title = ("VALIDATION_ERROR".equals(detail)
                || "COMPLAINT_NOT_ALLOWED".equals(detail)
                || "EVIDENCE_DELETED".equals(detail))
                        ? detail
                        : status.getReasonPhrase();
        return problem(status, title, detail);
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

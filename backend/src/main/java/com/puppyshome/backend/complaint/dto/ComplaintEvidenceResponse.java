package com.puppyshome.backend.complaint.dto;

import java.time.LocalDateTime;

public record ComplaintEvidenceResponse(
        Long id,
        Long complaintId,
        String type,
        String url,
        String mimeType,
        Long sizeBytes,
        String note,
        Long uploadedBy,
        LocalDateTime createdAt,
        LocalDateTime deletedAt,
        Long deletedBy) {
}

package com.puppyshome.backend.complaint.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record ComplaintResponse(
        Long id,
        Long serviceRequestId,
        Long customerId,
        LocalDate relatedDate,
        String content,
        String status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}

package com.puppyshome.backend.complaint.dto;

import java.time.LocalDateTime;

public record ComplaintMessageResponse(
        Long id,
        Long complaintId,
        Long senderId,
        String senderDisplayName,
        String kind,
        String content,
        LocalDateTime createdAt) {
}

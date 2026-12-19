package com.puppyshome.backend.review.dto;

import java.time.LocalDateTime;

public record ReviewResponse(
        Long id,
        Long userId,
        String customerDisplayName,
        Long serviceRequestId,
        Long serviceId,
        Integer rating,
        String content,
        String moderationStatus,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}

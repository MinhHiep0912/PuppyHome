package com.puppyshome.backend.review.dto;

import java.time.LocalDateTime;

public record ReviewModerationResponse(
        Long id,
        Long actorId,
        String actorDisplayName,
        String fromStatus,
        String toStatus,
        String reason,
        LocalDateTime createdAt) {
}

package com.puppyshome.backend.audit.dto;

import java.time.LocalDateTime;

public record AuditLogResponse(
        Long id,
        Long actorId,
        String actorDisplayName,
        String action,
        String objectType,
        Long objectId,
        String beforeSummary,
        String afterSummary,
        String changeReason,
        String ip,
        LocalDateTime createdAt) {
}

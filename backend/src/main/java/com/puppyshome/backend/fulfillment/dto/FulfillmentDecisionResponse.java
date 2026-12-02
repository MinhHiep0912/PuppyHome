package com.puppyshome.backend.fulfillment.dto;

import java.time.LocalDateTime;

public record FulfillmentDecisionResponse(
        Long id,
        Long serviceRequestId,
        Long adminId,
        int daysCompensated,
        String reason,
        LocalDateTime decidedAt,
        LocalDateTime createdAt,
        LocalDateTime endAt) {
}

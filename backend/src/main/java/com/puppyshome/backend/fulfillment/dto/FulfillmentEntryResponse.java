package com.puppyshome.backend.fulfillment.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record FulfillmentEntryResponse(
        Long id,
        Long serviceRequestId,
        LocalDate serviceDate,
        LocalDateTime periodStartAt,
        LocalDateTime periodEndAt,
        String status,
        String result,
        Long filledBy,
        String filledByDisplayName,
        Long updatedBy,
        String updatedByDisplayName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        boolean requiresReview) {
}

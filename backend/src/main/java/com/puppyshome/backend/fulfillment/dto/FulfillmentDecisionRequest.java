package com.puppyshome.backend.fulfillment.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record FulfillmentDecisionRequest(
        @NotNull @Min(0) Integer daysCompensated,
        @NotBlank @Size(max = 500) String reason) {
}

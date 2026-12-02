package com.puppyshome.backend.fulfillment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.LocalDate;

public record FulfillmentUpsertRequest(
        @NotNull LocalDate serviceDate,
        @NotBlank @Pattern(regexp = "DONE|MISSED") String status,
        String result) {
}

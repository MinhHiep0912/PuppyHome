package com.puppyshome.backend.complaint.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record ComplaintCreateRequest(
        @NotNull LocalDate relatedDate,
        @NotBlank String content) {
}

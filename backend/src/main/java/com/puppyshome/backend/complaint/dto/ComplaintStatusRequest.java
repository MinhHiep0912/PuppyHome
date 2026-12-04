package com.puppyshome.backend.complaint.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ComplaintStatusRequest(
        @NotBlank
        @Pattern(regexp = "REVIEWING")
        String status) {
}

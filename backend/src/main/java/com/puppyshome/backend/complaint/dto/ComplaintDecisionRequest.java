package com.puppyshome.backend.complaint.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ComplaintDecisionRequest(
        @NotBlank
        @Pattern(regexp = "ACCEPT|REJECT")
        String decision,
        @Size(max = 500)
        String reason) {
}

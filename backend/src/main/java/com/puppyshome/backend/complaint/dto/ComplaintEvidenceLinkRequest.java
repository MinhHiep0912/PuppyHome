package com.puppyshome.backend.complaint.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ComplaintEvidenceLinkRequest(
        @NotBlank
        @Pattern(regexp = "LINK")
        String type,
        @NotBlank
        @Size(max = 1000)
        String url,
        @Size(max = 500)
        String note) {
}

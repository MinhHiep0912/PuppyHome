package com.puppyshome.backend.complaint.dto;

import jakarta.validation.constraints.NotBlank;

public record ComplaintMessageRequest(
        @NotBlank String content,
        Boolean requestMoreInfo) {
}

package com.puppyshome.backend.review.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReviewModerationRequest(
        @NotBlank(message = "Trạng thái duyệt là bắt buộc.") String status,
        @Size(max = 500, message = "Lý do tối đa 500 ký tự.") String reason) {
}

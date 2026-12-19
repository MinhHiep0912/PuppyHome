package com.puppyshome.backend.review.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewCreateRequest(
        @NotNull(message = "Rating là bắt buộc.") @Min(value = 1, message = "Rating phải từ 1 đến 5.") @Max(value = 5, message = "Rating phải từ 1 đến 5.") Integer rating,
        @Size(max = 1000, message = "Nội dung tối đa 1000 ký tự.") String content) {
}

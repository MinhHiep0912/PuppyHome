package com.puppyshome.backend.review.dto;

import java.util.List;

public record ReviewDetailResponse(
        ReviewResponse review,
        List<ReviewModerationResponse> moderationHistory) {
}

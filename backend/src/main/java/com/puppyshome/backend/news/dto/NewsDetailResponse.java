package com.puppyshome.backend.news.dto;

import java.time.LocalDateTime;

public record NewsDetailResponse(
        Long id,
        String title,
        String slug,
        String category,
        String summary,
        String content,
        String coverImageUrl,
        String externalLink,
        LocalDateTime publishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}

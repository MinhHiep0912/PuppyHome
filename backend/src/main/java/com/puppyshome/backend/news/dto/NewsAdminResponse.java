package com.puppyshome.backend.news.dto;

import java.time.LocalDateTime;

public record NewsAdminResponse(
        Long id,
        String title,
        String slug,
        String category,
        String summary,
        String content,
        String coverImageUrl,
        String externalLink,
        String status,
        Long authorId,
        Long updatedBy,
        LocalDateTime publishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}

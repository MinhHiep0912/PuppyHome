package com.puppyshome.backend.news.dto;

import java.time.LocalDateTime;

public record NewsAdminListItemResponse(
        Long id,
        String title,
        String slug,
        String category,
        String summary,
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

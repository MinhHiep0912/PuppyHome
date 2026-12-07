package com.puppyshome.backend.news.dto;

import java.time.LocalDateTime;

public record NewsPublicListItemResponse(
        Long id,
        String title,
        String slug,
        String category,
        String summary,
        String coverImageUrl,
        String externalLink,
        LocalDateTime publishedAt
) {
}

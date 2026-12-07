package com.puppyshome.backend.news.dto;

import java.util.List;

public record NewsPageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}

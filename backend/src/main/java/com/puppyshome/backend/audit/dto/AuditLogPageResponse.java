package com.puppyshome.backend.audit.dto;

import java.util.List;

public record AuditLogPageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}

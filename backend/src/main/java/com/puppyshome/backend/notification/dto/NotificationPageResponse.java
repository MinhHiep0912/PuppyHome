package com.puppyshome.backend.notification.dto;

import java.util.List;

public record NotificationPageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        long unreadCount) {
}

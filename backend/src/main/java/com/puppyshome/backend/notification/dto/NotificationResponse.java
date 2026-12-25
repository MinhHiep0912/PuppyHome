package com.puppyshome.backend.notification.dto;

import java.time.LocalDateTime;

public record NotificationResponse(
        Long id,
        String type,
        String title,
        String messageRef,
        boolean read,
        LocalDateTime createdAt) {
}

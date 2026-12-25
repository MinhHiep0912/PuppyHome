package com.puppyshome.backend.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "notifications")
public class NotificationEntity {

    public static final String TYPE_SYSTEM = "SYSTEM";
    public static final String TYPE_TASK = "TASK";
    public static final String TYPE_REQUEST = "REQUEST";
    public static final String TYPE_COMPLAINT = "COMPLAINT";
    public static final String TYPE_FULFILLMENT = "FULFILLMENT";
    public static final String TYPE_NEWS = "NEWS";

    private static final java.util.Set<String> ALLOWED_TYPES = java.util.Set.of(
            TYPE_SYSTEM,
            TYPE_TASK,
            TYPE_REQUEST,
            TYPE_COMPLAINT,
            TYPE_FULFILLMENT,
            TYPE_NEWS);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @Column(name = "recipient_id", nullable = false)
    private Long recipientId;

    @Column(name = "type", nullable = false, length = 32)
    private String type;

    @Column(name = "title", length = 255)
    private String title;

    @Column(name = "message_ref", length = 255)
    private String messageRef;

    @Column(name = "`read`", nullable = false)
    private boolean read;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected NotificationEntity() {
    }

    public NotificationEntity(Long recipientId, String type, String messageRef) {
        this(recipientId, type, null, messageRef);
    }

    public NotificationEntity(
            Long recipientId,
            String type,
            String title,
            String messageRef) {
        if (!ALLOWED_TYPES.contains(type)) {
            throw new IllegalArgumentException("Invalid notification type: " + type);
        }
        this.recipientId = recipientId;
        this.type = type;
        this.title = title == null || title.isBlank()
                ? null
                : title.length() > 255 ? title.substring(0, 255) : title;
        this.messageRef = messageRef;
        this.read = false;
    }

    public void markRead() {
        this.read = true;
    }

    public Long getId() {
        return id;
    }

    public Long getRecipientId() {
        return recipientId;
    }

    public String getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getMessageRef() {
        return messageRef;
    }

    public boolean isRead() {
        return read;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}

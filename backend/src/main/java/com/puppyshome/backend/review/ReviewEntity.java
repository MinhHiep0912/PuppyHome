package com.puppyshome.backend.review;

import com.puppyshome.backend.auth.UserEntity;
import com.puppyshome.backend.servicerequest.ServiceRequestEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;

import java.sql.Types;
import java.time.LocalDateTime;

@Entity
@Table(name = "reviews")
public class ReviewEntity {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_request_id", nullable = false)
    private ServiceRequestEntity serviceRequest;

    @JdbcTypeCode(Types.TINYINT)
    @Column(name = "rating", nullable = false)
    private Integer rating;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "content")
    private String content;

    @Column(name = "moderation_status", nullable = false, length = 16)
    private String moderationStatus;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    protected ReviewEntity() {
    }

    public ReviewEntity(UserEntity user, ServiceRequestEntity serviceRequest,
            Integer rating, String content) {
        this.user = user;
        this.serviceRequest = serviceRequest;
        this.rating = rating;
        this.content = content;
        this.moderationStatus = STATUS_PENDING;
    }

    public void moderate(String status) {
        this.moderationStatus = status;
    }

    public Long getId() {
        return id;
    }

    public UserEntity getUser() {
        return user;
    }

    public Long getUserId() {
        return user.getId();
    }

    public String getCustomerDisplayName() {
        return user.getDisplayName();
    }

    public ServiceRequestEntity getServiceRequest() {
        return serviceRequest;
    }

    public Long getServiceRequestId() {
        return serviceRequest.getId();
    }

    public Long getServiceId() {
        return serviceRequest.getServiceId();
    }

    public Integer getRating() {
        return rating;
    }

    public String getContent() {
        return content;
    }

    public String getModerationStatus() {
        return moderationStatus;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}

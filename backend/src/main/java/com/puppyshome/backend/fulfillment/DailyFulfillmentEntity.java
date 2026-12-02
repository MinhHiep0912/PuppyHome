package com.puppyshome.backend.fulfillment;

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

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "daily_fulfillments")
public class DailyFulfillmentEntity {

    public static final String STATUS_DONE = "DONE";
    public static final String STATUS_MISSED = "MISSED";
    public static final String STATUS_PENDING = "PENDING";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_request_id", nullable = false)
    private ServiceRequestEntity serviceRequest;

    @Column(name = "service_date", nullable = false)
    private LocalDate serviceDate;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "result", columnDefinition = "text")
    private String result;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "filled_by", nullable = false)
    private UserEntity filledBy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "updated_by", nullable = false)
    private UserEntity updatedBy;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    protected DailyFulfillmentEntity() {
    }

    DailyFulfillmentEntity(
            ServiceRequestEntity serviceRequest,
            LocalDate serviceDate,
            String status,
            String result,
            UserEntity filledBy,
            UserEntity updatedBy) {
        this.serviceRequest = serviceRequest;
        this.serviceDate = serviceDate;
        this.status = status;
        this.result = result;
        this.filledBy = filledBy;
        this.updatedBy = updatedBy;
    }

    void update(String status, String result, UserEntity updatedBy) {
        this.status = status;
        this.result = result;
        this.updatedBy = updatedBy;
    }

    public Long getId() {
        return id;
    }

    public ServiceRequestEntity getServiceRequest() {
        return serviceRequest;
    }

    public Long getServiceRequestId() {
        return serviceRequest.getId();
    }

    public LocalDate getServiceDate() {
        return serviceDate;
    }

    public String getStatus() {
        return status;
    }

    public String getResult() {
        return result;
    }

    public UserEntity getFilledBy() {
        return filledBy;
    }

    public UserEntity getUpdatedBy() {
        return updatedBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}

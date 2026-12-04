package com.puppyshome.backend.complaint;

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
@Table(name = "complaints")
public class ComplaintEntity {

    public static final String STATUS_OPEN = "OPEN";
    public static final String STATUS_REVIEWING = "REVIEWING";
    public static final String STATUS_WAITING_CUSTOMER = "WAITING_CUSTOMER";
    public static final String STATUS_RESOLVED = "RESOLVED";
    public static final String STATUS_REJECTED = "REJECTED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_request_id", nullable = false)
    private ServiceRequestEntity serviceRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private UserEntity customer;

    @Column(name = "related_date", nullable = false)
    private LocalDate relatedDate;

    @Column(name = "content", nullable = false, columnDefinition = "text")
    private String content;

    @Column(name = "status", nullable = false, length = 24)
    private String status;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    protected ComplaintEntity() {
    }

    ComplaintEntity(
            ServiceRequestEntity serviceRequest,
            UserEntity customer,
            LocalDate relatedDate,
            String content) {
        this.serviceRequest = serviceRequest;
        this.customer = customer;
        this.relatedDate = relatedDate;
        this.content = content;
        this.status = STATUS_OPEN;
    }

    void updateStatus(String status) {
        this.status = status;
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

    public Long getCustomerId() {
        return customer.getId();
    }

    public LocalDate getRelatedDate() {
        return relatedDate;
    }

    public String getContent() {
        return content;
    }

    public String getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}

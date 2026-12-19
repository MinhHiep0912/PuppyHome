package com.puppyshome.backend.review;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<ReviewEntity, Long> {
    boolean existsByUser_IdAndServiceRequest_Id(Long userId, Long serviceRequestId);
    Optional<ReviewEntity> findByUser_IdAndServiceRequest_Id(Long userId, Long serviceRequestId);

    @Query("SELECT r FROM ReviewEntity r WHERE r.serviceRequest.service.id = :serviceId AND r.moderationStatus = 'APPROVED' ORDER BY r.createdAt DESC, r.id DESC")
    List<ReviewEntity> findApprovedByServiceId(@Param("serviceId") Long serviceId);

    List<ReviewEntity> findAllByUser_IdOrderByCreatedAtDescIdDesc(Long userId);
    List<ReviewEntity> findAllByModerationStatusOrderByCreatedAtDescIdDesc(String status);
    List<ReviewEntity> findAllByOrderByCreatedAtDescIdDesc();
}

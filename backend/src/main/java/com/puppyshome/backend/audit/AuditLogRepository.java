package com.puppyshome.backend.audit;

import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long> {

    @Query("SELECT a FROM AuditLogEntity a "
            + "WHERE (:actorId IS NULL OR a.actorId = :actorId) "
            + "AND (:action IS NULL OR a.action = :action) "
            + "AND (:objectType IS NULL OR a.objectType = :objectType) "
            + "AND (:objectId IS NULL OR a.objectId = :objectId) "
            + "AND (:fromDate IS NULL OR a.createdAt >= :fromDate) "
            + "AND (:toDate IS NULL OR a.createdAt < :toDate) "
            + "ORDER BY a.createdAt DESC, a.id DESC")
    Page<AuditLogEntity> search(
            @Param("actorId") Long actorId,
            @Param("action") String action,
            @Param("objectType") String objectType,
            @Param("objectId") Long objectId,
            @Param("fromDate") LocalDateTime fromDate,
            @Param("toDate") LocalDateTime toDate,
            Pageable pageable);
}

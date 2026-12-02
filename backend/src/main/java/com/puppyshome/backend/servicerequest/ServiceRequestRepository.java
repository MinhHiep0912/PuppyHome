package com.puppyshome.backend.servicerequest;

import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ServiceRequestRepository
        extends JpaRepository<ServiceRequestEntity, Long> {

    List<ServiceRequestEntity> findAllByCustomer_IdOrderByIdAsc(Long customerId);

    List<ServiceRequestEntity> findAllByOrderByIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ServiceRequestEntity r WHERE r.id = :id")
    Optional<ServiceRequestEntity> findByIdForUpdate(@Param("id") Long id);
}

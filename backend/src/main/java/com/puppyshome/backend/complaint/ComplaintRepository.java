package com.puppyshome.backend.complaint;

import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ComplaintRepository extends JpaRepository<ComplaintEntity, Long> {

    List<ComplaintEntity> findAllByOrderByIdDesc();

    List<ComplaintEntity> findAllByCustomer_IdOrderByIdDesc(Long customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ComplaintEntity c WHERE c.id = :id")
    Optional<ComplaintEntity> findByIdForUpdate(@Param("id") Long id);
}

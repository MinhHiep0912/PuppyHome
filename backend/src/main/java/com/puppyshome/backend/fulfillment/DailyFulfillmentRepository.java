package com.puppyshome.backend.fulfillment;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DailyFulfillmentRepository
        extends JpaRepository<DailyFulfillmentEntity, Long> {

    List<DailyFulfillmentEntity> findByServiceRequest_IdOrderByServiceDateAsc(
            Long serviceRequestId);

    Optional<DailyFulfillmentEntity> findByServiceRequest_IdAndServiceDate(
            Long serviceRequestId, LocalDate serviceDate);
}

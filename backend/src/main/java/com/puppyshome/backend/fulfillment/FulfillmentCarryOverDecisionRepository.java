package com.puppyshome.backend.fulfillment;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FulfillmentCarryOverDecisionRepository
        extends JpaRepository<FulfillmentCarryOverDecisionEntity, Long> {

    List<FulfillmentCarryOverDecisionEntity> findByServiceRequest_IdOrderByIdAsc(Long serviceRequestId);
}

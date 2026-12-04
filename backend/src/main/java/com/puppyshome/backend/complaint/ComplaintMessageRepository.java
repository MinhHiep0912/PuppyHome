package com.puppyshome.backend.complaint;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ComplaintMessageRepository
        extends JpaRepository<ComplaintMessageEntity, Long> {

    List<ComplaintMessageEntity> findAllByComplaint_IdOrderByIdAsc(Long complaintId);
}

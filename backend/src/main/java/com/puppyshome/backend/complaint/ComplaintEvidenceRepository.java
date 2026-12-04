package com.puppyshome.backend.complaint;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ComplaintEvidenceRepository
        extends JpaRepository<ComplaintEvidenceEntity, Long> {

    List<ComplaintEvidenceEntity> findAllByComplaint_IdOrderByIdAsc(Long complaintId);

    Optional<ComplaintEvidenceEntity> findByIdAndComplaint_Id(
            Long id,
            Long complaintId);
}

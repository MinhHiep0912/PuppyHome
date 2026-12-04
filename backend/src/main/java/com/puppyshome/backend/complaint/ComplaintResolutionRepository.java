package com.puppyshome.backend.complaint;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ComplaintResolutionRepository
        extends JpaRepository<ComplaintResolutionEntity, Long> {
}

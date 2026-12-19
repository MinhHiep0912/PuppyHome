package com.puppyshome.backend.review;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReviewModerationRepository
        extends JpaRepository<ReviewModerationEntity, Long> {
    List<ReviewModerationEntity> findAllByReview_IdOrderByCreatedAtAscIdAsc(Long reviewId);
}

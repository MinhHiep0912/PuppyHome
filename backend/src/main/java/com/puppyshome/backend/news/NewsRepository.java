package com.puppyshome.backend.news;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface NewsRepository extends JpaRepository<NewsEntity, Long> {

    Page<NewsEntity> findAllByStatusOrderByPublishedAtDescIdDesc(
            String status,
            Pageable pageable);

    Page<NewsEntity> findAllByStatusAndCategoryOrderByPublishedAtDescIdDesc(
            String status,
            String category,
            Pageable pageable);

    Page<NewsEntity> findAllByOrderByPublishedAtDescIdDesc(Pageable pageable);

    Page<NewsEntity> findAllByCategoryOrderByPublishedAtDescIdDesc(
            String category,
            Pageable pageable);

    Optional<NewsEntity> findBySlugAndStatus(String slug, String status);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);
}

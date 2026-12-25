package com.puppyshome.backend.news;

import com.puppyshome.backend.auth.RoleEntity;
import com.puppyshome.backend.auth.UserEntity;
import com.puppyshome.backend.auth.UserRepository;
import com.puppyshome.backend.audit.AuditService;
import com.puppyshome.backend.notification.NotificationEntity;
import com.puppyshome.backend.notification.NotificationService;
import com.puppyshome.backend.news.dto.NewsAdminListItemResponse;
import com.puppyshome.backend.news.dto.NewsAdminResponse;
import com.puppyshome.backend.news.dto.NewsCreateRequest;
import com.puppyshome.backend.news.dto.NewsDetailResponse;
import com.puppyshome.backend.news.dto.NewsPageResponse;
import com.puppyshome.backend.news.dto.NewsPublicListItemResponse;
import com.puppyshome.backend.news.dto.NewsUpdateRequest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.URISyntaxException;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

@Service
public class NewsService {

    private static final String PUBLISHED = "PUBLISHED";
    private static final String UNPUBLISHED = "UNPUBLISHED";
    private static final String[] CATEGORIES = { "QUEST", "EVENT", "LOCATION" };
    private static final ZoneId APPLICATION_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final NewsRepository newsRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final NotificationService notificationService;

    @PersistenceContext
    private EntityManager entityManager;

    public NewsService(
            NewsRepository newsRepository,
            UserRepository userRepository,
            AuditService auditService,
            NotificationService notificationService) {
        this.newsRepository = newsRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public NewsPageResponse<NewsPublicListItemResponse> getPublishedNews(
            int page,
            int size,
            String category) {
        validatePagination(page, size);
        validateCategory(category);
        PageRequest pageable = PageRequest.of(page, size);
        Page<NewsEntity> result = category == null
                ? newsRepository.findAllByStatusOrderByPublishedAtDescIdDesc(
                        PUBLISHED, pageable)
                : newsRepository
                        .findAllByStatusAndCategoryOrderByPublishedAtDescIdDesc(
                                PUBLISHED, category, pageable);
        return publicPage(result);
    }

    @Transactional(readOnly = true)
    public NewsDetailResponse getPublishedNewsBySlug(String slug) {
        NewsEntity news = newsRepository.findBySlugAndStatus(slug, PUBLISHED)
                .orElseThrow(() -> notFound("Không tìm thấy tin tức."));
        return toDetailResponse(news);
    }

    @Transactional(readOnly = true)
    public NewsPageResponse<NewsAdminListItemResponse> getAdminNews(
            int page,
            int size,
            String status) {
        validatePagination(page, size);
        validateStatus(status);
        PageRequest pageable = PageRequest.of(page, size);
        Page<NewsEntity> result;
        if (status == null) {
            result = newsRepository.findAllByOrderByPublishedAtDescIdDesc(
                    pageable);
        } else {
            result = newsRepository.findAllByStatusOrderByPublishedAtDescIdDesc(
                    status, pageable);
        }
        return adminPage(result);
    }

    @Transactional
    public NewsAdminResponse createNews(
            Authentication authentication,
            NewsCreateRequest request) {
        validateCategory(request.category());
        validateStatus(request.status());
        validateUrl(request.coverImageUrl());
        validateUrl(request.externalLink());

        UserEntity author = getAdmin(authentication);
        String title = request.title().trim();
        String status = request.status() == null ? PUBLISHED : request.status();
        String slug = requestedSlug(request.slug(), title, null);
        LocalDateTime publishedAt = PUBLISHED.equals(status)
                ? now()
                : null;
        NewsEntity news = new NewsEntity(
                title,
                slug,
                request.category(),
                normalizeOptional(request.summary()),
                request.content(),
                normalizeOptional(request.coverImageUrl()),
                normalizeOptional(request.externalLink()),
                status,
                author.getId(),
                publishedAt);
        NewsEntity saved = saveAndRefresh(news);
        auditService.record(
                "NEWS_CREATE",
                "NEWS",
                saved.getId(),
                null,
                Map.of(
                        "title", saved.getTitle(),
                        "slug", saved.getSlug(),
                        "status", saved.getStatus()),
                null);
        if (PUBLISHED.equals(saved.getStatus())) {
            notificationService.notifyRole(
                    RoleEntity.CODE_CUSTOMER,
                    NotificationEntity.TYPE_NEWS,
                    "Tin tức mới: " + saved.getTitle(),
                    "news:" + saved.getSlug());
        }
        return toAdminResponse(saved);
    }

    @Transactional
    public NewsAdminResponse updateNews(
            Authentication authentication,
            Long id,
            NewsUpdateRequest request) {
        if (!hasUpdates(request)) {
            throw validationError();
        }

        NewsEntity news = newsRepository.findById(id)
                .orElseThrow(() -> notFound("Không tìm thấy tin tức."));
        UserEntity editor = getAdmin(authentication);
        boolean wasPublished = PUBLISHED.equals(news.getStatus());
        String previousTitle = news.getTitle();
        String previousSlug = news.getSlug();

        String title = request.isTitleProvided()
                ? requireNonBlank(request.getTitle()).trim()
                : news.getTitle();
        if (title.length() > 255) {
            throw validationError();
        }
        String category = request.isCategoryProvided()
                ? requireCategory(request.getCategory())
                : news.getCategory();
        String summary = request.isSummaryProvided()
                ? normalizeOptional(request.getSummary())
                : news.getSummary();
        if (summary != null && summary.length() > 500) {
            throw validationError();
        }
        String content = request.isContentProvided()
                ? requireNonBlank(request.getContent())
                : news.getContent();
        String coverImageUrl = request.isCoverImageUrlProvided()
                ? normalizeOptional(request.getCoverImageUrl())
                : news.getCoverImageUrl();
        String externalLink = request.isExternalLinkProvided()
                ? normalizeOptional(request.getExternalLink())
                : news.getExternalLink();
        validateUrl(coverImageUrl);
        validateUrl(externalLink);
        String status = request.isStatusProvided()
                ? requireStatus(request.getStatus())
                : news.getStatus();

        String slug;
        if (request.isSlugProvided()) {
            slug = requestedSlug(request.getSlug(), title, id);
        } else if (request.isTitleProvided()) {
            slug = generatedSlug(title, id);
        } else {
            slug = news.getSlug();
        }

        LocalDateTime publishedAt = news.getPublishedAt();
        if (PUBLISHED.equals(status)
                && (!PUBLISHED.equals(news.getStatus()) || publishedAt == null)) {
            publishedAt = now();
        }

        news.update(
                title,
                slug,
                category,
                summary,
                content,
                coverImageUrl,
                externalLink,
                status,
                editor.getId(),
                publishedAt);
        NewsEntity saved = saveAndRefresh(news);
        auditService.record(
                "NEWS_UPDATE",
                "NEWS",
                saved.getId(),
                Map.of(
                        "title", previousTitle,
                        "slug", previousSlug,
                        "status", wasPublished ? PUBLISHED : UNPUBLISHED),
                Map.of(
                        "title", saved.getTitle(),
                        "slug", saved.getSlug(),
                        "status", saved.getStatus()),
                null);
        if (PUBLISHED.equals(saved.getStatus()) && !wasPublished) {
            notificationService.notifyRole(
                    RoleEntity.CODE_CUSTOMER,
                    NotificationEntity.TYPE_NEWS,
                    "Tin tức mới: " + saved.getTitle(),
                    "news:" + saved.getSlug());
        }
        return toAdminResponse(saved);
    }

    @Transactional
    public void deleteNews(Long id) {
        NewsEntity news = newsRepository.findById(id)
                .orElseThrow(() -> notFound("Không tìm thấy tin tức."));
        auditService.record(
                "NEWS_DELETE",
                "NEWS",
                news.getId(),
                Map.of(
                        "title", news.getTitle(),
                        "slug", news.getSlug(),
                        "status", news.getStatus()),
                null,
                null);
        newsRepository.delete(news);
        newsRepository.flush();
    }

    private NewsEntity saveAndRefresh(NewsEntity news) {
        try {
            NewsEntity saved = newsRepository.saveAndFlush(news);
            entityManager.refresh(saved);
            return saved;
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "SLUG_EXISTS",
                    exception);
        }
    }

    private UserEntity getAdmin(Authentication authentication) {
        return userRepository.findByLoginIdentifier(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Không tìm thấy tài khoản Admin."));
    }

    private String requestedSlug(String requestedSlug, String title, Long id) {
        if (requestedSlug == null || requestedSlug.isBlank()) {
            return generatedSlug(title, id);
        }
        String slug = requestedSlug.trim();
        if (slug.length() > 255 || !slug.matches("[a-z0-9-]+")) {
            throw validationError();
        }
        boolean exists = id == null
                ? newsRepository.existsBySlug(slug)
                : newsRepository.existsBySlugAndIdNot(slug, id);
        if (exists) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "SLUG_EXISTS");
        }
        return slug;
    }

    private String generatedSlug(String title, Long id) {
        String normalized = title.replace('đ', 'd').replace('Đ', 'D');
        normalized = Normalizer.normalize(normalized, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        String base = normalized.isBlank() ? "news" : normalized;
        int suffix = 1;
        while (true) {
            String ending = suffix == 1 ? "" : "-" + suffix;
            int baseLength = 255 - ending.length();
            String candidateBase = base.length() > baseLength
                    ? base.substring(0, baseLength).replaceAll("-+$", "")
                    : base;
            String candidate = candidateBase + ending;
            boolean exists = id == null
                    ? newsRepository.existsBySlug(candidate)
                    : newsRepository.existsBySlugAndIdNot(candidate, id);
            if (!exists) {
                return candidate;
            }
            suffix++;
        }
    }

    private void validateUrl(String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            if (!uri.isAbsolute()
                    || uri.getHost() == null
                    || uri.getUserInfo() != null
                    || !("http".equalsIgnoreCase(scheme)
                            || "https".equalsIgnoreCase(scheme))) {
                throw validationError();
            }
        } catch (URISyntaxException exception) {
            throw validationError();
        }
    }

    private void validatePagination(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw validationError();
        }
    }

    private void validateCategory(String category) {
        if (category != null && !Arrays.asList(CATEGORIES).contains(category)) {
            throw validationError();
        }
    }

    private String requireCategory(String category) {
        validateCategory(category);
        if (category == null) {
            throw validationError();
        }
        return category;
    }

    private void validateStatus(String status) {
        if (status != null
                && !PUBLISHED.equals(status)
                && !UNPUBLISHED.equals(status)) {
            throw validationError();
        }
    }

    private String requireStatus(String status) {
        validateStatus(status);
        if (status == null) {
            throw validationError();
        }
        return status;
    }

    private String requireNonBlank(String value) {
        if (value == null || value.isBlank()) {
            throw validationError();
        }
        return value;
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean hasUpdates(NewsUpdateRequest request) {
        return request.isTitleProvided()
                || request.isSlugProvided()
                || request.isCategoryProvided()
                || request.isSummaryProvided()
                || request.isContentProvided()
                || request.isCoverImageUrlProvided()
                || request.isExternalLinkProvided()
                || request.isStatusProvided();
    }

    private LocalDateTime now() {
        return LocalDateTime.now(APPLICATION_ZONE);
    }

    private <T> NewsPageResponse<T> page(
            Page<NewsEntity> source,
            Function<NewsEntity, T> mapper) {
        return new NewsPageResponse<>(
                source.getContent().stream().map(mapper).toList(),
                source.getNumber(),
                source.getSize(),
                source.getTotalElements(),
                source.getTotalPages());
    }

    private NewsPageResponse<NewsPublicListItemResponse> publicPage(
            Page<NewsEntity> source) {
        return page(source, this::toPublicListItem);
    }

    private NewsPageResponse<NewsAdminListItemResponse> adminPage(
            Page<NewsEntity> source) {
        return page(source, this::toAdminListItem);
    }

    private NewsPublicListItemResponse toPublicListItem(NewsEntity news) {
        return new NewsPublicListItemResponse(
                news.getId(),
                news.getTitle(),
                news.getSlug(),
                news.getCategory(),
                news.getSummary(),
                news.getCoverImageUrl(),
                news.getExternalLink(),
                news.getPublishedAt());
    }

    private NewsDetailResponse toDetailResponse(NewsEntity news) {
        return new NewsDetailResponse(
                news.getId(),
                news.getTitle(),
                news.getSlug(),
                news.getCategory(),
                news.getSummary(),
                news.getContent(),
                news.getCoverImageUrl(),
                news.getExternalLink(),
                news.getPublishedAt(),
                news.getCreatedAt(),
                news.getUpdatedAt());
    }

    private NewsAdminListItemResponse toAdminListItem(NewsEntity news) {
        return new NewsAdminListItemResponse(
                news.getId(),
                news.getTitle(),
                news.getSlug(),
                news.getCategory(),
                news.getSummary(),
                news.getCoverImageUrl(),
                news.getExternalLink(),
                news.getStatus(),
                news.getAuthorId(),
                news.getUpdatedBy(),
                news.getPublishedAt(),
                news.getCreatedAt(),
                news.getUpdatedAt());
    }

    private NewsAdminResponse toAdminResponse(NewsEntity news) {
        return new NewsAdminResponse(
                news.getId(),
                news.getTitle(),
                news.getSlug(),
                news.getCategory(),
                news.getSummary(),
                news.getContent(),
                news.getCoverImageUrl(),
                news.getExternalLink(),
                news.getStatus(),
                news.getAuthorId(),
                news.getUpdatedBy(),
                news.getPublishedAt(),
                news.getCreatedAt(),
                news.getUpdatedAt());
    }

    private ResponseStatusException validationError() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR");
    }

    private ResponseStatusException notFound(String detail) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, detail);
    }
}

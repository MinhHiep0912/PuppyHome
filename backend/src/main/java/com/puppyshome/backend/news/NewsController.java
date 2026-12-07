package com.puppyshome.backend.news;

import com.puppyshome.backend.news.dto.NewsAdminListItemResponse;
import com.puppyshome.backend.news.dto.NewsAdminResponse;
import com.puppyshome.backend.news.dto.NewsCreateRequest;
import com.puppyshome.backend.news.dto.NewsDetailResponse;
import com.puppyshome.backend.news.dto.NewsPageResponse;
import com.puppyshome.backend.news.dto.NewsPublicListItemResponse;
import com.puppyshome.backend.news.dto.NewsUpdateRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;

@RestController
@RequestMapping("/api")
public class NewsController {

    private final NewsService newsService;

    public NewsController(NewsService newsService) {
        this.newsService = newsService;
    }

    @GetMapping("/news")
    public ResponseEntity<NewsPageResponse<NewsPublicListItemResponse>> getNews(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String category) {
        return ResponseEntity.ok(
                newsService.getPublishedNews(page, size, category));
    }

    @GetMapping("/news/{slug}")
    public ResponseEntity<NewsDetailResponse> getNewsBySlug(
            @PathVariable String slug) {
        return ResponseEntity.ok(newsService.getPublishedNewsBySlug(slug));
    }

    @GetMapping("/admin/news")
    public ResponseEntity<NewsPageResponse<NewsAdminListItemResponse>> getAdminNews(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(newsService.getAdminNews(page, size, status));
    }

    @PostMapping("/admin/news")
    public ResponseEntity<NewsAdminResponse> createNews(
            Authentication authentication,
            @Valid @RequestBody NewsCreateRequest request) {
        NewsAdminResponse news = newsService.createNews(authentication, request);
        return ResponseEntity
                .created(URI.create("/api/admin/news/" + news.id()))
                .body(news);
    }

    @PutMapping("/admin/news/{id}")
    public ResponseEntity<NewsAdminResponse> updateNews(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody NewsUpdateRequest request) {
        return ResponseEntity.ok(
                newsService.updateNews(authentication, id, request));
    }

    @DeleteMapping("/admin/news/{id}")
    public ResponseEntity<Void> deleteNews(@PathVariable Long id) {
        newsService.deleteNews(id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(
            MethodArgumentNotValidException exception) {
        String detail = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .findFirst()
                .map(FieldError::getDefaultMessage)
                .orElse("Dữ liệu tin tức không hợp lệ.");
        return problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", detail);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ProblemDetail> handleInvalidInput(Exception exception) {
        return problem(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_ERROR",
                "Dữ liệu tin tức không hợp lệ.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> handleResponseStatus(
            ResponseStatusException exception) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        String detail = exception.getReason();
        String title = "VALIDATION_ERROR".equals(detail)
                || "SLUG_EXISTS".equals(detail)
                        ? detail
                        : status.getReasonPhrase();
        return problem(status, title, detail);
    }

    private ResponseEntity<ProblemDetail> problem(
            HttpStatus status,
            String title,
            String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return ResponseEntity.status(status).body(problem);
    }
}

package com.puppyshome.backend.news;

import com.puppyshome.backend.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class NewsApiIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String adminLogin;
    private long adminId;

    @BeforeEach
    void setUp() {
        adminLogin = "news-admin-" + randomSuffix();
        adminId = TestUsers.ensureUser(jdbcTemplate, adminLogin, "ADMIN");
    }

    @Test
    @Transactional
    void publicRoutesExposeOnlyPublishedNewsAndHideContentFromList()
            throws Exception {
        String suffix = randomSuffix();
        String publishedSlug = "public-news-" + suffix;
        String unpublishedSlug = "private-news-" + suffix;
        createNews(publishedSlug, "PUBLISHED");
        createNews(unpublishedSlug, "UNPUBLISHED");
        String eventSlug = "public-event-" + suffix;
        createNews(eventSlug, "PUBLISHED", "EVENT");

        mockMvc.perform(get("/api/news")
                        .param("category", "QUEST")
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(publishedSlug)))
                .andExpect(content().string(not(containsString(eventSlug))))
                .andExpect(content().string(not(containsString(unpublishedSlug))))
                .andExpect(jsonPath("$.content[0].content").doesNotExist());

        mockMvc.perform(get("/api/news/{slug}", unpublishedSlug))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/news/{slug}", publishedSlug))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("News body"));
    }

    @Test
    @Transactional
    void publicListSortsByPublishedAtThenIdDescending() throws Exception {
        String suffix = randomSuffix();
        String firstSlug = "sorted-news-first-" + suffix;
        String secondSlug = "sorted-news-second-" + suffix;
        Timestamp publishedAt = Timestamp.valueOf(
                LocalDateTime.of(2099, 1, 1, 0, 0));
        insertNews(firstSlug, publishedAt);
        insertNews(secondSlug, publishedAt);

        mockMvc.perform(get("/api/news")
                        .param("category", "EVENT")
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].slug").value(secondSlug))
                .andExpect(jsonPath("$.content[1].slug").value(firstSlug));
    }

    @Test
    @Transactional
    void adminRoutesRequireAdminAndMutationRequiresCsrf() throws Exception {
        mockMvc.perform(get("/api/admin/news"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/news")
                        .with(user("news-employee").roles("EMPLOYEE")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/news")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newsJson("No CSRF", "csrf-" + randomSuffix(),
                                "QUEST", "PUBLISHED")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/news")
                        .with(user("news-employee").roles("EMPLOYEE"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newsJson("No admin", "employee-" + randomSuffix(),
                                "QUEST", "PUBLISHED")))
                .andExpect(status().isForbidden());
    }

    @Test
    @Transactional
    void adminCanFilterAndPaginateNewsAndGenerateSlugFromTitle()
            throws Exception {
        String suffix = randomSuffix();
        String title = "Tin tức Tiếng Việt " + suffix;
        String generatedSlug = "tin-tuc-tieng-viet-" + suffix;

        mockMvc.perform(post("/api/admin/news")
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "title": "%s",
                                    "slug": "",
                                    "category": "EVENT",
                                    "content": "News body"
                                }
                                """.formatted(title)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value(generatedSlug))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty())
                .andExpect(jsonPath("$.authorId").value(adminId))
                .andExpect(jsonPath("$.updatedBy").value(adminId));

        mockMvc.perform(post("/api/admin/news")
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "title": "%s",
                                    "slug": "",
                                    "category": "EVENT",
                                    "content": "Second news"
                                }
                                """.formatted(title)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value(generatedSlug + "-2"));

        mockMvc.perform(get("/api/admin/news")
                        .with(admin())
                        .param("status", "PUBLISHED")
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").isNumber())
                .andExpect(jsonPath("$.content[0].content").doesNotExist());

        mockMvc.perform(get("/api/news")
                        .param("category", "EVENT")
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(generatedSlug)));

        mockMvc.perform(get("/api/news").param("category", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/admin/news")
                        .with(admin())
                        .param("size", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));
    }

    @Test
    @Transactional
    void validationDuplicateSlugAndInvalidUrlsReturnContractErrors()
            throws Exception {
        String slug = "unique-news-" + randomSuffix();
        mockMvc.perform(post("/api/admin/news")
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newsJson("News title", slug, "QUEST", "PUBLISHED")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/admin/news")
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newsJson("Another title", slug, "QUEST", "PUBLISHED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("SLUG_EXISTS"));

        mockMvc.perform(post("/api/admin/news")
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "title": " ",
                                    "category": "INVALID",
                                    "content": "body"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/admin/news")
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newsJson(
                                "Invalid slug", "Invalid Slug", "QUEST", "PUBLISHED")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/admin/news")
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "title": "Invalid link",
                                    "category": "QUEST",
                                    "content": "body",
                                    "externalLink": "javascript:alert(1)"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));
    }

    @Test
    @Transactional
    void partialUpdatePublishesNewsAndDeleteHardRemovesIt() throws Exception {
        String slug = "draft-news-" + randomSuffix();
        String location = createNews(slug, "UNPUBLISHED");
        long newsId = Long.parseLong(location.replace("/api/admin/news/", ""));

        mockMvc.perform(put("/api/admin/news/{id}", newsId)
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PUBLISHED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedBy").value(adminId))
                .andExpect(jsonPath("$.title").value("News title"));

        mockMvc.perform(delete("/api/admin/news/{id}", newsId)
                        .with(admin()).with(csrf()))
                .andExpect(status().isNoContent());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM news WHERE id = ?",
                Integer.class,
                newsId));

        mockMvc.perform(delete("/api/admin/news/{id}", newsId)
                        .with(admin()).with(csrf()))
                .andExpect(status().isNotFound());
    }

    private String createNews(String slug, String status) throws Exception {
        return createNews(slug, status, "QUEST");
    }

    private String createNews(
            String slug,
            String status,
            String category) throws Exception {
        return mockMvc.perform(post("/api/admin/news")
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(newsJson("News title", slug, category, status)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getHeader("Location");
    }

    private void insertNews(String slug, Timestamp publishedAt) {
        jdbcTemplate.update(
                """
                        INSERT INTO news (
                            title, slug, category, content, status,
                            author_id, updated_by, published_at)
                        VALUES (?, ?, 'EVENT', ?, 'PUBLISHED', ?, ?, ?)
                        """,
                "Sorted news",
                slug,
                "News body",
                adminId,
                adminId,
                publishedAt);
    }

    private String newsJson(
            String title,
            String slug,
            String category,
            String status) {
        return """
                {
                    "title": "%s",
                    "slug": "%s",
                    "category": "%s",
                    "summary": "Short summary",
                    "content": "News body",
                    "coverImageUrl": "https://example.test/cover.png",
                    "externalLink": "https://example.test/news",
                    "status": "%s"
                }
                """.formatted(title, slug, category, status);
    }

    private RequestPostProcessor admin() {
        return user(adminLogin).roles("ADMIN");
    }

    private String randomSuffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}

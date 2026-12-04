package com.puppyshome.backend.complaint;

import com.puppyshome.backend.support.TestUsers;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ComplaintApiIntegrationTests {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @TempDir
    static Path storageDirectory;

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "complaint.storage.directory",
                () -> storageDirectory.toAbsolutePath().toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @Transactional
    void customerCreatesForOwnedInProgressRequestAndRejectsOutOfTimelineDate()
            throws Exception {
        RequestFixture request = setupInProgressRequest("create");
        long customerId = jdbcTemplate.queryForObject(
                "SELECT customer_id FROM service_requests WHERE id = ?",
                Long.class,
                request.requestId());
        LocalDate firstServiceDate = LocalDate.of(2026, 1, 10);
        setRequestWindow(
                request.requestId(),
                firstServiceDate.atTime(10, 0),
                firstServiceDate.plusDays(2).atTime(10, 0));

        mockMvc.perform(post(
                        "/api/service-requests/{id}/complaints", request.requestId())
                        .with(customer(request.owner())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"relatedDate":"2026-01-11","content":"Service issue"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.serviceRequestId").value(request.requestId()))
                .andExpect(jsonPath("$.customerId").value(customerId))
                .andExpect(jsonPath("$.relatedDate").value("2026-01-11"))
                .andExpect(jsonPath("$.status").value("OPEN"));

        mockMvc.perform(post(
                        "/api/service-requests/{id}/complaints", request.requestId())
                        .with(customer(request.owner())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"relatedDate":"2026-01-20","content":"Outside"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("COMPLAINT_NOT_ALLOWED"));

        mockMvc.perform(post(
                        "/api/service-requests/{id}/complaints", request.requestId())
                        .with(customer(request.owner())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"relatedDate":"invalid-date","content":"Bad date"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));

        Integer pendingFulfillmentRows = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*) FROM daily_fulfillments
                        WHERE service_request_id = ? AND service_date = ?
                        """,
                Integer.class,
                request.requestId(),
                firstServiceDate.plusDays(1));
        assertEquals(0, pendingFulfillmentRows);

        Integer duplicateDateCount = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*) FROM complaints
                        WHERE service_request_id = ? AND related_date = ?
                        """,
                Integer.class,
                request.requestId(),
                firstServiceDate.plusDays(1));
        assertEquals(1, duplicateDateCount);

        mockMvc.perform(post(
                        "/api/service-requests/{id}/complaints", request.requestId())
                        .with(customer(request.owner())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"relatedDate":"2026-01-11","content":"Another report"}
                                """))
                .andExpect(status().isCreated());
        duplicateDateCount = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*) FROM complaints
                        WHERE service_request_id = ? AND related_date = ?
                        """,
                Integer.class,
                request.requestId(),
                firstServiceDate.plusDays(1));
        assertEquals(2, duplicateDateCount);
    }

    @Test
    @Transactional
    void ownershipCsrfAndAuthenticationAreEnforced() throws Exception {
        RequestFixture request = setupInProgressRequest("access");
        String otherCustomer = "complaint-other-" + suffix() + "@example.com";
        TestUsers.ensureCustomer(jdbcTemplate, otherCustomer);
        String body = """
                {"relatedDate":"%s","content":"Complaint"}
                """.formatted(LocalDate.now(ZONE));

        mockMvc.perform(post(
                        "/api/service-requests/{id}/complaints", request.requestId())
                        .with(customer(otherCustomer)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound());

        mockMvc.perform(post(
                        "/api/service-requests/{id}/complaints", request.requestId())
                        .with(customer(request.owner()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(post(
                        "/api/service-requests/{id}/complaints", request.requestId())
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/service-requests/{id}/status", request.requestId())
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DONE\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post(
                        "/api/service-requests/{id}/complaints", request.requestId())
                        .with(customer(request.owner())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("COMPLAINT_NOT_ALLOWED"));
    }

    @Test
    @Transactional
    void assignmentHistoryAllowsEmployeeMessagesButNotDecisionsAndTerminalIsFinal()
            throws Exception {
        RequestFixture request = setupInProgressRequest("workflow");
        String employee = "complaint-emp-" + suffix();
        TestUsers.ensureEmployee(jdbcTemplate, employee, "Complaint employee");
        mockMvc.perform(post("/api/tasks/{id}/claim", request.taskId())
                        .with(employee(employee)).with(csrf()))
                .andExpect(status().isOk());

        long complaintId = createComplaint(request.requestId(), request.owner());
        mockMvc.perform(get("/api/complaints/{id}", complaintId)
                        .with(employee(employee)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complaint.status").value("OPEN"));

        String otherEmployee = "complaint-not-assigned-" + suffix();
        TestUsers.ensureEmployee(jdbcTemplate, otherEmployee, "Not assigned");
        mockMvc.perform(get("/api/complaints/{id}", complaintId)
                        .with(employee(otherEmployee)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/complaints")
                        .with(customer(request.owner())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        LocalDateTime requestEndAt = readDateTime(
                "SELECT end_at FROM service_requests WHERE id = ?", request.requestId());
        LocalDateTime taskDeadlineAt = readDateTime(
                "SELECT deadline_at FROM tasks WHERE id = ?", request.taskId());

        mockMvc.perform(patch("/api/admin/complaints/{id}/status", complaintId)
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REVIEWING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVIEWING"));

        mockMvc.perform(post("/api/complaints/{id}/messages", complaintId)
                        .with(employee(employee)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Employee update\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("MESSAGE"));

        mockMvc.perform(post("/api/complaints/{id}/evidence", complaintId)
                        .with(employee(employee)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"LINK","url":"https://example.com/employee-evidence"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("LINK"));

        mockMvc.perform(post("/api/complaints/{id}/messages", complaintId)
                        .with(employee(employee)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content":"Forbidden request","requestMoreInfo":true}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/complaints/{id}/messages", complaintId)
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content":"Please add details","requestMoreInfo":true}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/complaints/{id}/messages", complaintId)
                        .with(customer(request.owner())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"More details\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/complaints/{id}/messages", complaintId)
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content":"One more detail","requestMoreInfo":true}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/complaints/{id}/messages", complaintId)
                        .with(customer(request.owner())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Final detail\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/complaints/{id}/decisions", complaintId)
                        .with(employee(employee)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACCEPT\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/complaints/{id}/decisions", complaintId)
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/complaints/{id}/decisions", complaintId)
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"REJECT","reason":"Not eligible"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        assertEquals(
                requestEndAt,
                readDateTime("SELECT end_at FROM service_requests WHERE id = ?",
                        request.requestId()));
        assertEquals(
                taskDeadlineAt,
                readDateTime("SELECT deadline_at FROM tasks WHERE id = ?",
                        request.taskId()));
        assertEquals(
                "IN_PROGRESS",
                jdbcTemplate.queryForObject(
                        "SELECT status FROM service_requests WHERE id = ?",
                        String.class,
                        request.requestId()));

        mockMvc.perform(post("/api/complaints/{id}/messages", complaintId)
                        .with(customer(request.owner())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Reopen\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("COMPLAINT_NOT_ALLOWED"));
    }

    @Test
    @Transactional
    void evidenceIsPrivateAndAdminDeletionLeavesTombstone() throws Exception {
        RequestFixture request = setupInProgressRequest("evidence");
        long complaintId = createComplaint(request.requestId(), request.owner());
        byte[] png = new byte[] {
                (byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 0
        };
        MockMultipartFile file = new MockMultipartFile(
                "file", "client-name.png", "image/png", png);

        mockMvc.perform(multipart(
                        "/api/complaints/{id}/evidence", complaintId)
                        .file(file)
                        .param("note", "Screenshot")
                        .with(customer(request.owner())).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("IMAGE"))
                .andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.nullValue()));
        long evidenceId = jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM complaint_evidence WHERE complaint_id = ?",
                Long.class,
                complaintId);

        mockMvc.perform(post("/api/complaints/{id}/evidence", complaintId)
                        .with(customer(request.owner())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"LINK","url":"https://example.com/report","note":"Source"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("LINK"))
                .andExpect(jsonPath("$.url").value("https://example.com/report"));

        mockMvc.perform(post("/api/complaints/{id}/evidence", complaintId)
                        .with(customer(request.owner())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"LINK","url":"javascript:alert(1)"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));

        mockMvc.perform(get(
                        "/api/complaints/{id}/evidence/{evidenceId}/content",
                        complaintId, evidenceId)
                        .with(customer(request.owner())))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(png));

        String otherEmployee = "complaint-unassigned-" + suffix();
        TestUsers.ensureEmployee(jdbcTemplate, otherEmployee, "Unassigned");
        mockMvc.perform(get(
                        "/api/complaints/{id}/evidence/{evidenceId}/content",
                        complaintId, evidenceId)
                        .with(employee(otherEmployee)))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete(
                        "/api/complaints/{id}/evidence/{evidenceId}",
                        complaintId, evidenceId)
                        .with(admin()).with(csrf()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/complaints/{id}/evidence", complaintId)
                        .with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].deletedAt").isNotEmpty())
                .andExpect(jsonPath("$[1].deletedAt").isEmpty());

        mockMvc.perform(get("/api/complaints/{id}/evidence", complaintId)
                        .with(customer(request.owner())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get(
                        "/api/complaints/{id}/evidence/{evidenceId}/content",
                        complaintId, evidenceId)
                        .with(customer(request.owner())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("EVIDENCE_DELETED"));
    }

    private long createComplaint(long requestId, String owner) throws Exception {
        mockMvc.perform(post(
                        "/api/service-requests/{id}/complaints", requestId)
                        .with(customer(owner)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"relatedDate":"%s","content":"Complaint"}
                                """.formatted(LocalDate.now(ZONE))))
                .andExpect(status().isCreated())
                .andReturn();
        return jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM complaints WHERE service_request_id = ?",
                Long.class,
                requestId);
    }

    private RequestFixture setupInProgressRequest(String tag) throws Exception {
        String owner = "complaint-" + tag + "-" + suffix() + "@example.com";
        TestUsers.ensureCustomer(jdbcTemplate, owner);
        long accountId = insertAccount(owner);
        long serviceId = insertService();
        var result = mockMvc.perform(post("/api/service-requests")
                        .with(customer(owner)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceId\":%d,\"gameAccountId\":%d}"
                                .formatted(serviceId, accountId)))
                .andExpect(status().isCreated())
                .andReturn();
        long requestId = Long.parseLong(
                result.getResponse().getHeader("Location")
                        .replace("/api/service-requests/", ""));
        mockMvc.perform(patch("/api/service-requests/{id}/status", requestId)
                        .with(admin()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());
        Long taskId = jdbcTemplate.queryForObject(
                "SELECT id FROM tasks WHERE service_request_id = ?",
                Long.class,
                requestId);
        return new RequestFixture(taskId, requestId, owner);
    }

    private void setRequestWindow(
            long requestId, LocalDateTime startAt, LocalDateTime endAt) {
        jdbcTemplate.update(
                "UPDATE service_requests SET start_at = ?, end_at = ? WHERE id = ?",
                java.sql.Timestamp.valueOf(startAt),
                java.sql.Timestamp.valueOf(endAt),
                requestId);
        entityManager.clear();
    }

    private LocalDateTime readDateTime(String query, long id) {
        return jdbcTemplate.queryForObject(
                query,
                (resultSet, rowNumber) ->
                        resultSet.getTimestamp(1).toLocalDateTime(),
                id);
    }

    private long insertAccount(String owner) {
        Long customerId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE login_identifier = ?",
                Long.class,
                owner);
        jdbcTemplate.update(
                """
                        INSERT INTO game_accounts (customer_id, name, nocape, status)
                        VALUES (?, ?, false, 'ACTIVE')
                        """,
                customerId,
                "Complaint account " + suffix());
        return jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM game_accounts WHERE customer_id = ?",
                Long.class,
                customerId);
    }

    private long insertService() {
        String slug = "complaint-service-" + suffix();
        jdbcTemplate.update(
                """
                        INSERT INTO services (
                            name, slug, status, sort_order,
                            price_amount, price_currency, price_unit)
                        VALUES ('Complaint service', ?, 'PUBLISHED', 1, 1000, 'VND', 'day')
                        """,
                slug);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM services WHERE slug = ?",
                Long.class,
                slug);
    }

    private RequestPostProcessor admin() {
        TestUsers.ensureUser(jdbcTemplate, "complaint-admin", "ADMIN");
        return user("complaint-admin").roles("ADMIN");
    }

    private RequestPostProcessor employee(String code) {
        return user(code).roles("EMPLOYEE");
    }

    private RequestPostProcessor customer(String email) {
        return user(email).roles("CUSTOMER");
    }

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private record RequestFixture(long taskId, long requestId, String owner) {
    }
}

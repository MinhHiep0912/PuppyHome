package com.puppyshome.backend.fulfillment;

import com.puppyshome.backend.support.TestUsers;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FulfillmentApiIntegrationTests {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @Transactional
    void timelineDerivesPendingPeriodsAcrossResetBoundaries() throws Exception {
        String owner = "ful-owner-" + suffix() + "@example.com";
        TestUsers.ensureCustomer(jdbcTemplate, owner);
        long accountId = insertAccount(owner);
        long serviceId = insertService();
        long requestId = createRequest(owner, serviceId, accountId);
        setRequestWindow(requestId,
                LocalDateTime.of(2026, 1, 10, 10, 0),
                LocalDateTime.of(2026, 1, 12, 10, 0));
        TestUsers.ensureUser(jdbcTemplate, "ful-admin", "ADMIN");

        mockMvc.perform(get("/api/service-requests/{id}/fulfillments", requestId)
                .with(customer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));

        mockMvc.perform(get("/api/service-requests/{id}/fulfillments", requestId)
                .with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].serviceDate").value("2026-01-10"))
                .andExpect(jsonPath("$[0].periodStartAt").value("2026-01-10T10:00:00"))
                .andExpect(jsonPath("$[0].periodEndAt").value("2026-01-10T15:00:00"))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].id").value(nullValue()))
                .andExpect(jsonPath("$[0].requiresReview").value(true))
                .andExpect(jsonPath("$[1].serviceDate").value("2026-01-11"))
                .andExpect(jsonPath("$[1].periodStartAt").value("2026-01-10T15:00:00"))
                .andExpect(jsonPath("$[1].periodEndAt").value("2026-01-11T15:00:00"))
                .andExpect(jsonPath("$[2].serviceDate").value("2026-01-12"))
                .andExpect(jsonPath("$[2].periodStartAt").value("2026-01-11T15:00:00"))
                .andExpect(jsonPath("$[2].periodEndAt").value("2026-01-12T10:00:00"))
                .andExpect(jsonPath("$[*].status",
                        contains("PENDING", "PENDING", "PENDING")));
    }

    @Test
    @Transactional
    void startExactlyAtResetUsesNextDayBoundary() throws Exception {
        String owner = "ful-edge-" + suffix() + "@example.com";
        TestUsers.ensureCustomer(jdbcTemplate, owner);
        long accountId = insertAccount(owner);
        long serviceId = insertService();
        long requestId = createRequest(owner, serviceId, accountId);
        setRequestWindow(requestId,
                LocalDateTime.of(2026, 1, 10, 15, 0),
                LocalDateTime.of(2026, 1, 11, 16, 0));
        TestUsers.ensureUser(jdbcTemplate, "ful-admin", "ADMIN");

        mockMvc.perform(get("/api/service-requests/{id}/fulfillments", requestId)
                .with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].serviceDate").value("2026-01-10"))
                .andExpect(jsonPath("$[0].periodStartAt").value("2026-01-10T15:00:00"))
                .andExpect(jsonPath("$[0].periodEndAt").value("2026-01-11T15:00:00"))
                .andExpect(jsonPath("$[1].serviceDate").value("2026-01-11"))
                .andExpect(jsonPath("$[1].periodEndAt").value("2026-01-11T16:00:00"));
    }

    @Test
    @Transactional
    void employeeUpsertIsIdempotentAndKeepsFilledBy() throws Exception {
        long[] ids = setupInProgressRequest("upsert");
        long requestId = ids[1];
        String employee = "ful-emp-" + suffix();
        long employeeId = TestUsers.ensureEmployee(
                jdbcTemplate, employee, "Nhân viên Fulfillment");
        claimTask(ids[0], employee);
        String today = LocalDate.now(ZONE).toString();

        mockMvc.perform(post("/api/service-requests/{id}/fulfillments", requestId)
                .with(employee(employee)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceDate\":\"%s\",\"status\":\"DONE\",\"result\":\"Hoàn thành tốt\"}"
                        .formatted(today)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.result").value("Hoàn thành tốt"))
                .andExpect(jsonPath("$.filledBy").value(employeeId))
                .andExpect(jsonPath("$.requiresReview").value(false));

        mockMvc.perform(post("/api/service-requests/{id}/fulfillments", requestId)
                .with(employee(employee)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceDate\":\"%s\",\"status\":\"MISSED\"}"
                        .formatted(today)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MISSED"));

        Integer rowCount = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*) FROM daily_fulfillments
                        WHERE service_request_id = ? AND service_date = ?
                        """,
                Integer.class,
                requestId,
                LocalDate.parse(today));
        assertEquals(1, rowCount);

        Long filledBy = jdbcTemplate.queryForObject(
                """
                        SELECT filled_by FROM daily_fulfillments
                        WHERE service_request_id = ? AND service_date = ?
                        """,
                Long.class,
                requestId,
                LocalDate.parse(today));
        assertEquals(employeeId, filledBy);

        mockMvc.perform(get("/api/service-requests/{id}/fulfillments", requestId)
                .with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath(
                        "$[?(@.serviceDate == '%s')].status".formatted(today),
                        contains("MISSED")));
    }

    @Test
    @Transactional
    void permissionMatrixAndValidationErrors() throws Exception {
        long[] ids = setupInProgressRequest("perm");
        long requestId = ids[1];
        String employee = "ful-emp-p-" + suffix();
        String otherEmployee = "ful-emp-q-" + suffix();
        TestUsers.ensureEmployee(jdbcTemplate, employee, "Người Được Giao");
        TestUsers.ensureEmployee(jdbcTemplate, otherEmployee, "Người Khác");
        claimTask(ids[0], employee);
        String today = LocalDate.now(ZONE).toString();
        String body = "{\"serviceDate\":\"%s\",\"status\":\"DONE\"}".formatted(today);

        mockMvc.perform(post("/api/service-requests/{id}/fulfillments", requestId)
                .with(employee(otherEmployee)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("FULFILLMENT_NOT_ALLOWED"));

        mockMvc.perform(get("/api/service-requests/{id}/fulfillments", requestId)
                .with(employee(otherEmployee)))
                .andExpect(status().isNotFound());

        String owner = "ful-cust-" + suffix() + "@example.com";
        TestUsers.ensureCustomer(jdbcTemplate, owner);
        mockMvc.perform(get("/api/service-requests/{id}/fulfillments", requestId)
                .with(customer(owner)))
                .andExpect(status().isNotFound());

        String otherOwner = "ful-cust2-" + suffix() + "@example.com";
        TestUsers.ensureCustomer(jdbcTemplate, otherOwner);
        mockMvc.perform(get("/api/service-requests/{id}/fulfillments", requestId)
                .with(customer(otherOwner)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/service-requests/{id}/fulfillments", requestId)
                .with(employee(employee)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceDate\":\"%s\",\"status\":\"PENDING\"}".formatted(today)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/service-requests/{id}/fulfillments", requestId)
                .with(employee(employee)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceDate\":\"not-a-date\",\"status\":\"DONE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/service-requests/{id}/fulfillments", requestId)
                .with(employee(employee))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/service-requests/{id}/fulfillments", requestId))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/service-requests/{id}/fulfillment-decisions",
                requestId)
                .with(employee(employee)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"daysCompensated\":1,\"reason\":\"Bù ngày\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @Transactional
    void adminCanOnlyEditExistingFulfillmentRows() throws Exception {
        long[] ids = setupInProgressRequest("admin-edit");
        long requestId = ids[1];
        String employee = "ful-emp-ae-" + suffix();
        TestUsers.ensureEmployee(jdbcTemplate, employee, "Người Ghi");
        claimTask(ids[0], employee);
        String today = LocalDate.now(ZONE).toString();
        String tomorrow = LocalDate.now(ZONE).plusDays(1).toString();

        mockMvc.perform(post("/api/service-requests/{id}/fulfillments", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceDate\":\"%s\",\"status\":\"DONE\"}".formatted(today)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("FULFILLMENT_NOT_ALLOWED"));

        mockMvc.perform(post("/api/service-requests/{id}/fulfillments", requestId)
                .with(employee(employee)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceDate\":\"%s\",\"status\":\"DONE\",\"result\":\"Xong\"}"
                        .formatted(today)))
                .andExpect(status().isOk());

        long adminId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE login_identifier = 'ful-admin'",
                Long.class);

        mockMvc.perform(post("/api/service-requests/{id}/fulfillments", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceDate\":\"%s\",\"status\":\"MISSED\",\"result\":\"Admin sửa\"}"
                        .formatted(today)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MISSED"))
                .andExpect(jsonPath("$.result").value("Admin sửa"))
                .andExpect(jsonPath("$.updatedBy").value(adminId));

        mockMvc.perform(post("/api/service-requests/{id}/fulfillments", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceDate\":\"%s\",\"status\":\"DONE\"}".formatted(tomorrow)))
                .andExpect(status().isConflict());
    }

    @Test
    @Transactional
    void decisionExtendsEndAtAndTaskDeadlineAtomically() throws Exception {
        String owner = "ful-dec-" + suffix() + "@example.com";
        TestUsers.ensureCustomer(jdbcTemplate, owner);
        long accountId = insertAccount(owner);
        long serviceId = insertService();
        long requestId = createRequest(owner, serviceId, accountId);
        LocalDateTime oldEnd = LocalDateTime.now(ZONE).minusDays(10).withNano(0);
        setRequestWindow(requestId,
                oldEnd.minusDays(30), oldEnd);
        TestUsers.ensureUser(jdbcTemplate, "ful-admin", "ADMIN");

        mockMvc.perform(patch("/api/service-requests/{id}/status", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());

        Long taskId = jdbcTemplate.queryForObject(
                "SELECT id FROM tasks WHERE service_request_id = ?",
                Long.class,
                requestId);
        jdbcTemplate.update(
                "UPDATE tasks SET deadline_at = ? WHERE id = ?",
                java.sql.Timestamp.valueOf(oldEnd),
                taskId);

        LocalDateTime expectedEnd = oldEnd.plusDays(2);
        mockMvc.perform(post(
                "/api/service-requests/{id}/fulfillment-decisions", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"daysCompensated\":2,\"reason\":\"Bù 2 ngày\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.daysCompensated").value(2))
                .andExpect(jsonPath("$.reason").value("Bù 2 ngày"))
                .andExpect(jsonPath("$.endAt").value(
                        org.hamcrest.Matchers.startsWith(
                                expectedEnd.toString().substring(0, 19))));

        LocalDateTime dbEnd = jdbcTemplate.queryForObject(
                "SELECT end_at FROM service_requests WHERE id = ?",
                (rs, rowNum) -> rs.getTimestamp(1).toLocalDateTime(),
                requestId);
        assertEquals(expectedEnd.withNano(0), dbEnd.withNano(0));

        LocalDateTime dbDeadline = jdbcTemplate.queryForObject(
                "SELECT deadline_at FROM tasks WHERE id = ?",
                (rs, rowNum) -> rs.getTimestamp(1).toLocalDateTime(),
                taskId);
        assertEquals(expectedEnd.withNano(0), dbDeadline.withNano(0));

        Integer decisionCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fulfillment_carry_over_decisions WHERE service_request_id = ?",
                Integer.class,
                requestId);
        assertEquals(1, decisionCount);

        mockMvc.perform(post(
                "/api/service-requests/{id}/fulfillment-decisions", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"daysCompensated\":0,\"reason\":\"Ghi nhận không bù\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.daysCompensated").value(0));

        decisionCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM fulfillment_carry_over_decisions WHERE service_request_id = ?",
                Integer.class,
                requestId);
        assertEquals(2, decisionCount);

        String taskStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM tasks WHERE id = ?",
                String.class,
                taskId);
        assertEquals("OPEN", taskStatus);
    }

    @Test
    @Transactional
    void decisionRejectedBeforeEndAtAndAfterTerminal() throws Exception {
        String owner = "ful-dec2-" + suffix() + "@example.com";
        TestUsers.ensureCustomer(jdbcTemplate, owner);
        long accountId = insertAccount(owner);
        long serviceId = insertService();
        long requestId = createRequest(owner, serviceId, accountId);
        TestUsers.ensureUser(jdbcTemplate, "ful-admin", "ADMIN");

        mockMvc.perform(post(
                "/api/service-requests/{id}/fulfillment-decisions", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"daysCompensated\":1,\"reason\":\"Quá sớm\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("FULFILLMENT_NOT_ALLOWED"));

        mockMvc.perform(post(
                "/api/service-requests/{id}/fulfillment-decisions", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"daysCompensated\":-1,\"reason\":\"Âm\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));

        mockMvc.perform(post(
                "/api/service-requests/{id}/fulfillment-decisions", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"daysCompensated\":1,\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));

        mockMvc.perform(patch("/api/service-requests/{id}/status", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isOk());

        LocalDateTime pastEnd = LocalDateTime.now(ZONE).minusDays(1).withNano(0);
        setRequestWindow(requestId, pastEnd.minusDays(30), pastEnd);

        mockMvc.perform(post(
                "/api/service-requests/{id}/fulfillment-decisions", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"daysCompensated\":1,\"reason\":\"Sau terminal\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("FULFILLMENT_NOT_ALLOWED"));

        mockMvc.perform(post("/api/service-requests/{id}/fulfillments", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceDate\":\"2026-01-10\",\"status\":\"DONE\"}"))
                .andExpect(status().isConflict());
    }

    private void claimTask(long taskId, String employee) throws Exception {
        mockMvc.perform(post("/api/tasks/{id}/claim", taskId)
                .with(employee(employee)).with(csrf()))
                .andExpect(status().isOk());
    }

    private long[] setupInProgressRequest(String tag) throws Exception {
        String owner = "ful-" + tag + "-" + suffix() + "@example.com";
        TestUsers.ensureCustomer(jdbcTemplate, owner);
        long accountId = insertAccount(owner);
        long serviceId = insertService();
        long requestId = createRequest(owner, serviceId, accountId);
        TestUsers.ensureUser(jdbcTemplate, "ful-admin", "ADMIN");

        mockMvc.perform(patch("/api/service-requests/{id}/status", requestId)
                .with(admin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());

        Long taskId = jdbcTemplate.queryForObject(
                "SELECT id FROM tasks WHERE service_request_id = ?",
                Long.class,
                requestId);
        return new long[] { taskId, requestId };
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

    private long insertAccount(String ownerEmail) {
        Long customerId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE login_identifier = ?",
                Long.class, ownerEmail);
        jdbcTemplate.update(
                "INSERT INTO game_accounts (customer_id, name, nocape, status) VALUES (?, ?, false, 'ACTIVE')",
                customerId,
                "Account " + suffix());
        return jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM game_accounts WHERE customer_id = ?",
                Long.class,
                customerId);
    }

    private long insertService() {
        String slug = "ful-service-" + suffix();
        jdbcTemplate.update(
                """
                        INSERT INTO services (
                            name, slug, status, sort_order,
                            price_amount, price_currency, price_unit)
                        VALUES ('Fulfillment service', ?, 'PUBLISHED', 1, 1000, 'VND', 'day')
                        """,
                slug);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM services WHERE slug = ?",
                Long.class,
                slug);
    }

    private long createRequest(String owner, long serviceId, long accountId)
            throws Exception {
        var result = mockMvc.perform(post("/api/service-requests")
                .with(customer(owner)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceId\": %d, \"gameAccountId\": %d}"
                        .formatted(serviceId, accountId)))
                .andExpect(status().isCreated())
                .andReturn();
        return Long.parseLong(
                result.getResponse().getHeader("Location")
                        .replace("/api/service-requests/", ""));
    }

    private RequestPostProcessor admin() {
        TestUsers.ensureUser(jdbcTemplate, "ful-admin", "ADMIN");
        return user("ful-admin").roles("ADMIN");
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
}

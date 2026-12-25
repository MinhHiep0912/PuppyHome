package com.puppyshome.backend.notification;

import java.util.UUID;

import com.puppyshome.backend.support.TestUsers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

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
class NotificationApiIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    void listsOnlyOwnNotificationsSortedAndCountsUnread() throws Exception {
        String owner = insertUser("notif-owner-" + suffix(), "CUSTOMER");
        String other = insertUser("notif-other-" + suffix(), "CUSTOMER");
        long ownerId = userId(owner);
        long otherId = userId(other);

        long older = insertNotification(ownerId, "REQUEST", "service-request:1");
        long newer = insertNotification(ownerId, "TASK", "task:2");
        insertNotification(otherId, "SYSTEM", "system:9");
        jdbcTemplate.update(
                "UPDATE notifications SET `read` = TRUE WHERE id = ?",
                older);
        jdbcTemplate.update(
                "UPDATE notifications SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.valueOf("2026-01-01 10:00:00"),
                older);
        jdbcTemplate.update(
                "UPDATE notifications SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.valueOf("2026-01-02 10:00:00"),
                newer);

        mockMvc.perform(get("/api/notifications").with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(newer))
                .andExpect(jsonPath("$.content[1].id").value(older))
                .andExpect(jsonPath("$.content[0].read").value(false))
                .andExpect(jsonPath("$.unreadCount").value(1))
                .andExpect(jsonPath("$.size").value(20));

        mockMvc.perform(get("/api/notifications").with(as(other)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].messageRef").value("system:9"));
    }

    @Test
    @Transactional
    void recipientMismatchReturnsNotFoundAndMarkReadIsIdempotent() throws Exception {
        String owner = insertUser("notif-mine-" + suffix(), "CUSTOMER");
        String intruder = insertUser("notif-intruder-" + suffix(), "CUSTOMER");
        long notificationId = insertNotification(userId(owner), "REQUEST", "service-request:3");

        mockMvc.perform(patch("/api/notifications/{id}/read", notificationId)
                .with(as(intruder)).with(csrf()))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/notifications/{id}/read", notificationId)
                .with(as(owner)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        mockMvc.perform(patch("/api/notifications/{id}/read", notificationId)
                .with(as(owner)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        Integer unread = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND `read` = FALSE",
                Integer.class,
                userId(owner));
        assertEquals(0, unread);
    }

    @Test
    @Transactional
    void markAllReadClearsOnlyOwnNotifications() throws Exception {
        String owner = insertUser("notif-all-" + suffix(), "CUSTOMER");
        String other = insertUser("notif-all-other-" + suffix(), "CUSTOMER");
        insertNotification(userId(owner), "REQUEST", "a:1");
        insertNotification(userId(owner), "TASK", "a:2");
        insertNotification(userId(other), "SYSTEM", "b:1");

        mockMvc.perform(post("/api/notifications/read-all")
                .with(as(owner)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));

        Integer ownerUnread = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND `read` = FALSE",
                Integer.class,
                userId(owner));
        Integer otherUnread = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND `read` = FALSE",
                Integer.class,
                userId(other));
        assertEquals(0, ownerUnread);
        assertEquals(1, otherUnread);
    }

    @Test
    @Transactional
    void paginationSizeIsValidatedAndDefaultsApply() throws Exception {
        String owner = insertUser("notif-page-" + suffix(), "CUSTOMER");

        mockMvc.perform(get("/api/notifications")
                .param("size", "51").with(as(owner)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/notifications")
                .param("size", "0").with(as(owner)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/notifications")
                .param("page", "-1").with(as(owner)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void serviceRequestCreationNotifiesAdminsOnly() throws Exception {
        String owner = insertCustomer("notif-event-" + suffix());
        String admin = insertUser("notif-admin-" + suffix(), "ADMIN");
        long adminId = userId(admin);
        long accountId = insertAccount(owner, "ACTIVE");
        long serviceId = insertService("Notif service", "1000", "PUBLISHED");

        var result = mockMvc.perform(post("/api/service-requests")
                .with(as(owner)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceId\": %d, \"gameAccountId\": %d}"
                        .formatted(serviceId, accountId)))
                .andExpect(status().isCreated())
                .andReturn();

        long requestId = Long.parseLong(
                result.getResponse().getHeader("Location")
                        .replace("/api/service-requests/", ""));

        Integer adminNotifications = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*) FROM notifications
                        WHERE recipient_id = ? AND type = 'REQUEST'
                          AND message_ref = ?
                        """,
                Integer.class,
                adminId,
                "service-request:" + requestId);
        assertEquals(1, adminNotifications);

        String adminTitle = jdbcTemplate.queryForObject(
                """
                        SELECT title FROM notifications
                        WHERE recipient_id = ? AND type = 'REQUEST'
                          AND message_ref = ?
                        """,
                String.class,
                adminId,
                "service-request:" + requestId);
        assertEquals("Yêu cầu dịch vụ mới #" + requestId, adminTitle);

        Long customerId = userId(owner);
        Integer customerNotifications = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*) FROM notifications
                        WHERE recipient_id = ? AND message_ref = ?
                        """,
                Integer.class,
                customerId,
                "service-request:" + requestId);
        assertEquals(0, customerNotifications);

        Integer auditRows = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*) FROM audit_logs
                        WHERE action = 'SERVICE_REQUEST_CREATE'
                          AND object_type = 'SERVICE_REQUEST'
                          AND object_id = ?
                        """,
                Integer.class,
                requestId);
        assertEquals(1, auditRows);
    }

    private long insertNotification(long recipientId, String type, String ref) {
        jdbcTemplate.update(
                "INSERT INTO notifications (recipient_id, type, message_ref) VALUES (?, ?, ?)",
                recipientId,
                type,
                ref);
        return jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM notifications WHERE recipient_id = ?",
                Long.class,
                recipientId);
    }

    private String insertUser(String login, String role) {
        TestUsers.ensureUser(jdbcTemplate, login, role);
        return login;
    }

    private String insertCustomer(String suffix) {
        String email = suffix + "@example.com";
        TestUsers.ensureCustomer(jdbcTemplate, email);
        return email;
    }

    private long insertAccount(String email, String status) {
        Long customerId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE login_identifier = ?",
                Long.class,
                email);
        jdbcTemplate.update(
                "INSERT INTO game_accounts (customer_id, name, nocape, status) VALUES (?, ?, false, ?)",
                customerId,
                "Account " + suffix(),
                status);
        return jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM game_accounts WHERE customer_id = ?",
                Long.class,
                customerId);
    }

    private long insertService(String name, String amount, String status) {
        String slug = "notif-service-" + suffix();
        jdbcTemplate.update(
                """
                        INSERT INTO services (
                            name, slug, status, sort_order,
                            price_amount, price_currency, price_unit)
                        VALUES (?, ?, ?, 1, ?, 'VND', 'day')
                        """,
                name,
                slug,
                status,
                amount == null ? null : new java.math.BigDecimal(amount));
        return jdbcTemplate.queryForObject(
                "SELECT id FROM services WHERE slug = ?",
                Long.class,
                slug);
    }

    private long userId(String login) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE login_identifier = ?",
                Long.class,
                login);
    }

    private RequestPostProcessor as(String login) {
        String role = jdbcTemplate.queryForObject(
                """
                        SELECT r.code FROM user_roles ur
                        JOIN roles r ON r.id = ur.role_id
                        JOIN users u ON u.id = ur.user_id
                        WHERE u.login_identifier = ?
                        LIMIT 1
                        """,
                String.class,
                login);
        return user(login).roles(role);
    }

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}

package com.puppyshome.backend.audit;

import java.util.UUID;

import com.puppyshome.backend.support.TestUsers;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuditLogApiIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @Transactional
    void adminListsLogsSortedWithActorNames() throws Exception {
        String admin = insertUser("audit-admin-" + suffix(), "ADMIN");
        long actorId = userId(admin);
        long first = insertAudit(actorId, "SERVICE_REQUEST_CREATE",
                "SERVICE_REQUEST", 101L);
        long second = insertAudit(actorId, "TASK_STATUS_CHANGE",
                "TASK", 55L);
        jdbcTemplate.update(
                "UPDATE audit_logs SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.valueOf("2026-01-01 10:00:00"), first);
        jdbcTemplate.update(
                "UPDATE audit_logs SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.valueOf("2026-01-02 10:00:00"), second);

        mockMvc.perform(get("/api/admin/audit-logs")
                .param("actorId", String.valueOf(actorId))
                .with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(second))
                .andExpect(jsonPath("$.content[0].action")
                        .value("TASK_STATUS_CHANGE"))
                .andExpect(jsonPath("$.content[0].actorDisplayName")
                        .value("User " + admin))
                .andExpect(jsonPath("$.content[1].objectType")
                        .value("SERVICE_REQUEST"))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    @Transactional
    void filtersAndPaginatesResults() throws Exception {
        String admin = insertUser("audit-filter-" + suffix(), "ADMIN");
        long actorId = userId(admin);
        insertAudit(actorId, "NEWS_CREATE", "NEWS", 7L);
        insertAudit(actorId, "REVIEW_MODERATE", "REVIEW", 9L);
        insertAudit(actorId, "NEWS_UPDATE", "NEWS", 8L);

        mockMvc.perform(get("/api/admin/audit-logs")
                .param("action", "NEWS_CREATE")
                .param("actorId", String.valueOf(actorId))
                .with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].objectId").value(7));

        mockMvc.perform(get("/api/admin/audit-logs")
                .param("objectType", "NEWS")
                .param("actorId", String.valueOf(actorId))
                .with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));

        mockMvc.perform(get("/api/admin/audit-logs")
                .param("actorId", String.valueOf(actorId + 9999))
                .with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        mockMvc.perform(get("/api/admin/audit-logs")
                .param("fromDate", "2026-01-02T00:00:00")
                .param("toDate", "2026-01-01T00:00:00")
                .with(as(admin)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/admin/audit-logs")
                .param("size", "51").with(as(admin)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/audit-logs")
                .param("page", "-1").with(as(admin)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/audit-logs")
                .param("fromDate", "not-a-date").with(as(admin)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    void nonAdminRolesAreForbiddenAndAnonymousIsUnauthorized()
            throws Exception {
        String customer = insertUser("audit-customer-" + suffix(), "CUSTOMER");
        String employee = insertUser("audit-employee-" + suffix(), "EMPLOYEE");

        mockMvc.perform(get("/api/admin/audit-logs").with(as(customer)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/audit-logs").with(as(employee)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/audit-logs"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void authEventsAreRecordedWithActorResolution() throws Exception {
        String username = "audit-login-" + suffix();
        String password = "Audit-Password-2026!";
        TestUsers.ensureUser(
                jdbcTemplate, username, "ADMIN",
                passwordEncoder.encode(password), "ACTIVE");

        Cookie csrfCookie = fetchCsrfCookie();

        mockMvc.perform(post("/api/auth/login")
                .cookie(csrfCookie)
                .header("X-XSRF-TOKEN", csrfCookie.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginJson(username, "Wrong-Password-2026!")))
                .andExpect(status().isUnauthorized());

        Integer failed = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*) FROM audit_logs
                        WHERE action = 'AUTH_LOGIN_FAILED'
                          AND object_type = 'USER'
                        """,
                Integer.class);
        assertTrue(failed != null && failed >= 1);

        Integer failedWithActor = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*) FROM audit_logs
                        WHERE action = 'AUTH_LOGIN_FAILED' AND actor_id IS NOT NULL
                        """,
                Integer.class);
        assertEquals(0, failedWithActor);

        mockMvc.perform(post("/api/auth/login")
                .cookie(csrfCookie)
                .header("X-XSRF-TOKEN", csrfCookie.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginJson(username, password)))
                .andExpect(status().isOk());

        Long actorId = userId(username);
        Integer success = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*) FROM audit_logs
                        WHERE action = 'AUTH_LOGIN_SUCCESS'
                          AND actor_id = ?
                        """,
                Integer.class,
                actorId);
        assertEquals(1, success);
    }

    @Test
    @Transactional
    void logoutWritesAuditEventWithoutSecrets() throws Exception {
        String admin = insertUser("audit-logout-" + suffix(), "ADMIN");
        long adminId = userId(admin);
        Cookie csrfCookie = fetchCsrfCookie();

        mockMvc.perform(post("/api/auth/logout")
                .with(as(admin))
                .cookie(csrfCookie)
                .header("X-XSRF-TOKEN", csrfCookie.getValue()))
                .andExpect(status().isNoContent());

        Integer logoutRows = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*) FROM audit_logs
                        WHERE action = 'AUTH_LOGOUT' AND actor_id = ?
                        """,
                Integer.class,
                adminId);
        assertEquals(1, logoutRows);

        assertNull(jdbcTemplate.queryForObject(
                """
                        SELECT before_summary FROM audit_logs
                        WHERE action = 'AUTH_LOGOUT' AND actor_id = ?
                        LIMIT 1
                        """,
                String.class,
                adminId));
    }

    private long insertAudit(
            Long actorId, String action, String objectType, Long objectId) {
        jdbcTemplate.update(
                """
                        INSERT INTO audit_logs (
                            actor_id, action, object_type, object_id,
                            before_summary, after_summary)
                        VALUES (?, ?, ?, ?, NULL, ?)
                        """,
                actorId,
                action,
                objectType,
                objectId,
                "{\"fields\":{\"status\":\"DONE\"},\"changeReason\":\"ok\"}");
        return jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM audit_logs WHERE actor_id = ?",
                Long.class,
                actorId);
    }

    private String insertUser(String login, String role) {
        TestUsers.ensureUser(jdbcTemplate, login, role);
        return login;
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

    private Cookie fetchCsrfCookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(cookie);
        return cookie;
    }

    private String loginJson(String username, String password) {
        return """
                {"username": "%s", "password": "%s"}
                """.formatted(username, password);
    }

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}

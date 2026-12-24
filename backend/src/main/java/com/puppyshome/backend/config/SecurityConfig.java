package com.puppyshome.backend.config;

import com.puppyshome.backend.audit.AuditService;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityContextRepository securityContextRepository,
            AuditService auditService) throws Exception {

        http
                .csrf(csrf -> csrf.spa())
                .securityContext(context -> context.securityContextRepository(
                        securityContextRepository))
                .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(
                        (request, response, exception) -> response.sendError(
                                HttpServletResponse.SC_UNAUTHORIZED)))
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler(
                                (request, response, authentication) -> {
                                    auditService.recordAuthEvent(
                                            "AUTH_LOGOUT", authentication, request);
                                    response.setStatus(
                                            HttpServletResponse.SC_NO_CONTENT);
                                }))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/health",
                                "/api/services",
                                "/api/services/*/reviews",
                                "/api/news",
                                "/api/news/**",
                                "/api/auth/csrf")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/auth/me")
                        .authenticated()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/auth/login",
                                "/api/auth/register",
                                "/api/auth/logout")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/game-accounts",
                                "/api/game-accounts/**")
                        .authenticated()
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/service-requests",
                                "/api/service-requests/**")
                        .authenticated()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/service-requests")
                        .hasRole("CUSTOMER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/service-requests/*/reviews")
                        .hasRole("CUSTOMER")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/reviews/mine")
                        .hasRole("CUSTOMER")
                        .requestMatchers(
                                "/api/admin/reviews",
                                "/api/admin/reviews/**")
                        .hasRole("ADMIN")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/service-requests/*/cancel")
                        .hasRole("CUSTOMER")
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/service-requests/*/status")
                        .hasRole("ADMIN")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/service-requests/*/fulfillments")
                        .hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/service-requests/*/fulfillment-decisions")
                        .hasRole("ADMIN")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/complaints",
                                "/api/complaints/**")
                        .hasAnyRole("CUSTOMER", "EMPLOYEE", "ADMIN")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/service-requests/*/complaints")
                        .hasRole("CUSTOMER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/complaints/*/evidence",
                                "/api/complaints/*/messages")
                        .hasAnyRole("CUSTOMER", "EMPLOYEE", "ADMIN")
                        .requestMatchers(
                                HttpMethod.DELETE,
                                "/api/complaints/*/evidence/*")
                        .hasRole("ADMIN")
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/admin/complaints/*/status")
                        .hasRole("ADMIN")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/complaints/*/decisions")
                        .hasRole("ADMIN")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/game-accounts/*/invitation-codes")
                        .hasAnyRole("CUSTOMER", "ADMIN")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/invitation-codes/*/mark-used")
                        .hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/invitation-codes/*")
                        .hasAnyRole("CUSTOMER", "ADMIN")
                        .requestMatchers(
                                HttpMethod.DELETE,
                                "/api/invitation-codes/*")
                        .hasAnyRole("CUSTOMER", "ADMIN")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/tasks",
                                "/api/tasks/**")
                        .hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/tasks/*/claim",
                                "/api/tasks/*/release")
                        .hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/tasks/*/reassign")
                        .hasRole("ADMIN")
                        .requestMatchers(
                                "/api/admin/employees",
                                "/api/admin/employees/**")
                        .hasRole("ADMIN")
                        .requestMatchers(
                                "/api/game-accounts",
                                "/api/game-accounts/**")
                        .hasRole("CUSTOMER")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/notifications")
                        .authenticated()
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/notifications/*/read")
                        .authenticated()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/notifications/read-all")
                        .authenticated()
                        .requestMatchers(
                                "/api/admin/audit-logs",
                                "/api/admin/audit-logs/**")
                        .hasRole("ADMIN")
                        .requestMatchers(
                                "/api/admin/services",
                                "/api/admin/services/**")
                        .hasRole("ADMIN")
                        .requestMatchers(
                                "/api/admin/news",
                                "/api/admin/news/**")
                        .hasRole("ADMIN")
                        .anyRequest().denyAll());

        return http.build();
    }
}
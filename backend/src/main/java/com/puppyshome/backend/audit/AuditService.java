package com.puppyshome.backend.audit;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import com.puppyshome.backend.audit.dto.AuditLogPageResponse;
import com.puppyshome.backend.audit.dto.AuditLogResponse;
import com.puppyshome.backend.auth.UserEntity;
import com.puppyshome.backend.auth.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class AuditService {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;

    private static final Pattern SENSITIVE_KEY = Pattern.compile(
            ".*(password|passwd|pwd|token|cookie|session|otp|secret"
                    + "|credential|hash|authorization|jwt|csrf|xsrf).*");
    private static final Pattern IP_PATTERN = Pattern.compile("^[0-9A-Fa-f.:]{3,45}$");

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    public AuditService(
            AuditLogRepository auditLogRepository,
            UserRepository userRepository,
            ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void record(
            String action,
            String objectType,
            Long objectId,
            Map<String, ?> before,
            Map<String, ?> after,
            String reason) {
        Long actorId = currentActorId();
        recordAs(actorId, action, objectType, objectId, before, after, reason);
    }

    @Transactional
    public void recordAs(
            Long actorId,
            String action,
            String objectType,
            Long objectId,
            Map<String, ?> before,
            Map<String, ?> after,
            String reason) {
        auditLogRepository.save(new AuditLogEntity(
                actorId,
                action,
                objectType,
                objectId,
                toSummaryJson(before, null),
                toSummaryJson(after, reason),
                currentIp()));
    }

    @Transactional
    public void recordAuthEvent(
            String action,
            Authentication authentication,
            HttpServletRequest request) {
        Long actorId = null;
        if (authentication != null && authentication.getName() != null) {
            actorId = userRepository
                    .findByLoginIdentifier(authentication.getName())
                    .map(UserEntity::getId)
                    .orElse(null);
        }
        auditLogRepository.save(new AuditLogEntity(
                actorId,
                action,
                "USER",
                actorId,
                null,
                null,
                sanitizeIp(request == null ? null : request.getRemoteAddr())));
    }

    @Transactional(readOnly = true)
    public AuditLogPageResponse<AuditLogResponse> getAuditLogs(
            Long actorId,
            String action,
            String objectType,
            Long objectId,
            LocalDateTime fromDate,
            LocalDateTime toDate,
            int page,
            int size) {
        validatePagination(page, size);
        Page<AuditLogEntity> result = auditLogRepository.search(
                actorId,
                normalizeFilter(action),
                normalizeFilter(objectType),
                objectId,
                fromDate,
                toDate,
                PageRequest.of(page, size,
                        Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        Map<Long, String> actorNames = resolveActorNames(result.getContent());
        return new AuditLogPageResponse<>(
                result.getContent().stream()
                        .map(entry -> toResponse(entry, actorNames))
                        .toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    private Long currentActorId() {
        Authentication authentication = SecurityContextHolder.getContext()
                .getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            return null;
        }
        return userRepository.findByLoginIdentifier(authentication.getName())
                .map(UserEntity::getId)
                .orElse(null);
    }

    private String currentIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return sanitizeIp(attributes.getRequest().getRemoteAddr());
        }
        return null;
    }

    private String sanitizeIp(String ip) {
        if (ip == null || ip.isBlank() || !IP_PATTERN.matcher(ip).matches()) {
            return null;
        }
        return ip.length() <= 45 ? ip : null;
    }

    private String toSummaryJson(Map<String, ?> fields, String changeReason) {
        if (fields == null && changeReason == null) {
            return null;
        }
        ObjectNode envelope = objectMapper.createObjectNode();
        ObjectNode sanitized = objectMapper.createObjectNode();
        if (fields != null) {
            fields.forEach((key, value) -> putSanitized(sanitized, key, value));
        }
        envelope.set("fields", sanitized);
        if (changeReason != null && !changeReason.isBlank()) {
            envelope.put("changeReason", changeReason.trim());
        }
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (JacksonException exception) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private void putSanitized(
            ObjectNode target,
            String key,
            Object value) {
        if (key == null || SENSITIVE_KEY.matcher(key).matches()) {
            return;
        }
        if (value instanceof Map<?, ?> map) {
            ObjectNode nested = target.putObject(key);
            ((Map<String, ?>) map).forEach(
                    (nestedKey, nestedValue) -> putSanitized(nested, nestedKey, nestedValue));
        } else if (value instanceof List<?> list) {
            var array = target.putArray(key);
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    ObjectNode nested = array.addObject();
                    ((Map<String, ?>) map).forEach(
                            (nestedKey, nestedValue) -> putSanitized(nested, nestedKey, nestedValue));
                } else {
                    array.addPOJO(item);
                }
            }
        } else {
            target.putPOJO(key, value);
        }
    }

    private Map<Long, String> resolveActorNames(List<AuditLogEntity> entries) {
        List<Long> actorIds = entries.stream()
                .map(AuditLogEntity::getActorId)
                .filter(id -> id != null)
                .distinct()
                .toList();
        if (actorIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        userRepository.findAllById(actorIds)
                .forEach(user -> names.put(user.getId(), user.getDisplayName()));
        return names;
    }

    private AuditLogResponse toResponse(
            AuditLogEntity entry,
            Map<Long, String> actorNames) {
        return new AuditLogResponse(
                entry.getId(),
                entry.getActorId(),
                entry.getActorId() == null
                        ? null
                        : actorNames.get(entry.getActorId()),
                entry.getAction(),
                entry.getObjectType(),
                entry.getObjectId(),
                entry.getBeforeSummary(),
                entry.getAfterSummary(),
                extractChangeReason(entry.getAfterSummary()),
                entry.getIp(),
                entry.getCreatedAt());
    }

    private String extractChangeReason(String afterSummary) {
        if (afterSummary == null || afterSummary.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(afterSummary);
            JsonNode reason = node.get("changeReason");
            return reason != null && reason.isTextual()
                    ? reason.asText()
                    : null;
        } catch (JacksonException exception) {
            return null;
        }
    }

    private String normalizeFilter(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void validatePagination(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        }
    }
}

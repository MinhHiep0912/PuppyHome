package com.puppyshome.backend.notification;

import com.puppyshome.backend.auth.AccessContext;
import com.puppyshome.backend.auth.AccessContextResolver;
import com.puppyshome.backend.auth.RoleEntity;
import com.puppyshome.backend.auth.UserEntity;
import com.puppyshome.backend.auth.UserRepository;
import com.puppyshome.backend.notification.dto.NotificationPageResponse;
import com.puppyshome.backend.notification.dto.NotificationResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class NotificationService {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final AccessContextResolver accessContextResolver;

    public NotificationService(
            NotificationRepository notificationRepository,
            UserRepository userRepository,
            AccessContextResolver accessContextResolver) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.accessContextResolver = accessContextResolver;
    }

    @Transactional(readOnly = true)
    public NotificationPageResponse<NotificationResponse> getNotifications(
            Authentication authentication,
            int page,
            int size) {
        validatePagination(page, size);
        AccessContext context = accessContextResolver.resolve(authentication);
        Page<NotificationEntity> result = notificationRepository
                .findAllByRecipientIdOrderByCreatedAtDescIdDesc(
                        context.userId(),
                        PageRequest.of(page, size,
                                Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        return new NotificationPageResponse<>(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                notificationRepository.countByRecipientIdAndReadFalse(
                        context.userId()));
    }

    @Transactional
    public NotificationResponse markRead(
            Authentication authentication,
            Long id) {
        AccessContext context = accessContextResolver.resolve(authentication);
        NotificationEntity notification = notificationRepository
                .findByIdAndRecipientId(id, context.userId())
                .orElseThrow(() -> notFound("Không tìm thấy notification."));
        notification.markRead();
        notificationRepository.saveAndFlush(notification);
        return toResponse(notification);
    }

    @Transactional
    public long markAllRead(Authentication authentication) {
        AccessContext context = accessContextResolver.resolve(authentication);
        notificationRepository.markAllRead(context.userId());
        return 0;
    }

    @Transactional
    public void notify(Long recipientId, String type, String messageRef) {
        notify(recipientId, type, null, messageRef);
    }

    @Transactional
    public void notify(
            Long recipientId,
            String type,
            String title,
            String messageRef) {
        if (recipientId == null) {
            return;
        }
        notificationRepository.saveAndFlush(
                new NotificationEntity(recipientId, type, title, messageRef));
    }

    @Transactional
    public void notifyRole(String roleCode, String type, String messageRef) {
        notifyRole(roleCode, type, null, messageRef);
    }

    @Transactional
    public void notifyRole(
            String roleCode,
            String type,
            String title,
            String messageRef) {
        List<UserEntity> recipients = userRepository
                .findAllByRoles_CodeAndStatus(roleCode, UserEntity.STATUS_ACTIVE);
        for (UserEntity recipient : recipients) {
            notificationRepository.save(
                    new NotificationEntity(
                            recipient.getId(), type, title, messageRef));
        }
        notificationRepository.flush();
    }

    private void validatePagination(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        }
    }

    private NotificationResponse toResponse(NotificationEntity notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getMessageRef(),
                notification.isRead(),
                notification.getCreatedAt());
    }

    private ResponseStatusException notFound(String detail) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, detail);
    }
}

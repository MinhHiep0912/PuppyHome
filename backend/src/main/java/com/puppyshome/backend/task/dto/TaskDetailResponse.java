package com.puppyshome.backend.task.dto;

import java.time.LocalDateTime;
import java.util.List;

public record TaskDetailResponse(
        Long id,
        Long serviceRequestId,
        String title,
        String description,
        String status,
        Long currentAssigneeId,
        String assigneeDisplayName,
        LocalDateTime deadlineAt,
        String gameAccountName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Long gameAccountId,
        List<TaskInvitationCodeResponse> invitationCodes) {
}

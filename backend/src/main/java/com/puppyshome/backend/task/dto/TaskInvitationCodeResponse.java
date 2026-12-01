package com.puppyshome.backend.task.dto;

import java.time.LocalDateTime;

public record TaskInvitationCodeResponse(
        Long id,
        String code,
        String note,
        String relation,
        String usedByDisplayName,
        LocalDateTime usedAt) {

    public static final String RELATION_UNUSED = "UNUSED";
    public static final String RELATION_USED_BY_ME = "USED_BY_ME";
    public static final String RELATION_USED_BY_OTHER = "USED_BY_OTHER";
}

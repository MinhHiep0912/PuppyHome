package com.puppyshome.backend.auth.dto;

import java.util.List;

public record LoginResponse(
        String username,
        Long userId,
        List<String> authorities
) {
}
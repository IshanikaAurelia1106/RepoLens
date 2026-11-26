package com.repolens.dto;

import java.time.Instant;

public record AuthUserDto(
        boolean authenticated,
        Long id,
        String username,
        String displayName,
        String email,
        String avatarUrl,
        boolean demo,
        boolean githubConnected,
        String githubLogin,
        String githubProfileUrl,
        Instant lastSyncAt,
        String lastSyncStatus,
        Integer rateLimitRemaining,
        Instant rateLimitResetAt
) {}

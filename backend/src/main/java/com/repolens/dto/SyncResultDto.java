package com.repolens.dto;

import java.time.Instant;

public record SyncResultDto(
        Long logId,
        String status,
        String syncType,
        int reposSynced,
        int commitsSynced,
        int issuesSynced,
        int prsSynced,
        int releasesSynced,
        String message,
        Instant startedAt,
        Instant completedAt
) {}

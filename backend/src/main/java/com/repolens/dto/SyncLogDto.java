package com.repolens.dto;

import java.time.Instant;

public record SyncLogDto(
        Long id,
        Long repositoryId,
        String repositoryFullName,
        String syncType,
        String status,
        int reposSynced,
        int commitsSynced,
        int issuesSynced,
        int prsSynced,
        int releasesSynced,
        String errorMessage,
        Instant startedAt,
        Instant completedAt
) {}

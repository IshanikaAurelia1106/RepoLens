package com.repolens.dto;

import java.time.Instant;

public record RepositoryDto(
        Long id,
        Long githubRepoId,
        String name,
        String fullName,
        String ownerLogin,
        String ownerAvatarUrl,
        String description,
        String htmlUrl,
        String defaultBranch,
        String language,
        int starsCount,
        int forksCount,
        int watchersCount,
        int openIssuesCount,
        boolean isPrivate,
        boolean isStarred,
        boolean isArchived,
        boolean isFork,
        Instant pushedAt,
        Instant lastSyncedAt,
        String syncStatus,
        String dependenciesStatus,
        String dependenciesMessage
) {}

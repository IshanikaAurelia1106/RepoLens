package com.repolens.dto;

import java.time.Instant;

public record PullRequestDto(
        Long id,
        Long repositoryId,
        String repositoryFullName,
        int prNumber,
        String title,
        String body,
        String state,
        boolean draft,
        boolean merged,
        String reviewStatus,
        String authorLogin,
        String authorAvatarUrl,
        String headBranch,
        String baseBranch,
        String htmlUrl,
        Instant createdAt,
        Instant updatedAt,
        Instant mergedAt,
        Instant closedAt
) {}

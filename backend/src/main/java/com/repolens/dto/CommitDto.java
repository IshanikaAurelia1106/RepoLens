package com.repolens.dto;

import java.time.Instant;

public record CommitDto(
        Long id,
        Long repositoryId,
        String repositoryFullName,
        String sha,
        String shortSha,
        String message,
        String authorName,
        String authorEmail,
        String authorLogin,
        String authorAvatarUrl,
        String branchName,
        String htmlUrl,
        Instant committedAt
) {}

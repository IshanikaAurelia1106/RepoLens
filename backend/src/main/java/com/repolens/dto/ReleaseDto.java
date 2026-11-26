package com.repolens.dto;

import java.time.Instant;

public record ReleaseDto(
        Long id,
        Long repositoryId,
        String repositoryFullName,
        Long githubReleaseId,
        String name,
        String tagName,
        String authorLogin,
        String authorAvatarUrl,
        String body,
        boolean draft,
        boolean prerelease,
        boolean latest,
        String htmlUrl,
        Instant publishedAt
) {}

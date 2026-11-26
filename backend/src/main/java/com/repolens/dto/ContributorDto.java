package com.repolens.dto;

import java.time.Instant;

public record ContributorDto(
        Long id,
        Long githubUserId,
        String username,
        String fullName,
        String email,
        String avatarUrl,
        String profileUrl,
        int totalCommits,
        int totalPullRequests,
        int totalIssuesCreated,
        String mostActiveRepository,
        Long mostActiveRepositoryId,
        Instant lastContributionAt
) {}

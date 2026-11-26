package com.repolens.dto;

import java.time.Instant;

public record TopContributorDto(
        Long id,
        String username,
        String fullName,
        String avatarUrl,
        int totalCommits,
        int totalPullRequests,
        int totalIssuesCreated,
        Instant lastContributionAt
) {}

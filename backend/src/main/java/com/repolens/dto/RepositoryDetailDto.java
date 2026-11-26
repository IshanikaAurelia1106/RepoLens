package com.repolens.dto;

import java.util.List;

public record RepositoryDetailDto(
        RepositoryDto repository,
        long commitsCount,
        long contributorsCount,
        long openIssuesCount,
        long closedIssuesCount,
        long totalPullRequestsCount,
        long mergedPullRequestsCount,
        long releasesCount,
        long dependenciesCount,
        List<ActivitySeriesPoint> recentActivity,
        List<ContributorSummary> topContributors
) {
    public record ActivitySeriesPoint(String date, long commits) {}

    public record ContributorSummary(
            Long id,
            String username,
            String fullName,
            String avatarUrl,
            int commitsCount,
            int pullRequestsCount,
            int issuesCount
    ) {}
}

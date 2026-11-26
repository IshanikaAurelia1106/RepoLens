package com.repolens.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record DashboardSummaryDto(
        long totalRepositories,
        long totalContributors,
        long totalIssues,
        long openIssues,
        long closedIssues,
        long totalPullRequests,
        long mergedPullRequests,
        long unmergedPullRequests,
        long totalCommits,
        long totalReleases,
        long totalDependencies,
        Map<String, Long> languageDistribution,
        DatabaseStatusDto databaseStatus
) {
    public record DatabaseStatusDto(
            boolean connected,
            String engine,
            Instant lastSuccessfulSyncAt,
            String syncStatus,
            String lastSyncMessage
    ) {}
}

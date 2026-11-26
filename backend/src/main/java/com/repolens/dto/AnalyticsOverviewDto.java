package com.repolens.dto;

import java.util.List;
import java.util.Map;

public record AnalyticsOverviewDto(
        String rangeLabel,
        String startDate,
        String endDate,
        long totalCommitsInRange,
        long totalPrsInRange,
        long mergedPrsInRange,
        double prMergeRatePercent,
        long totalIssuesInRange,
        long closedIssuesInRange,
        Double avgIssueResolutionHours,
        Map<String, Long> languageDistribution,
        List<RepoGrowthPoint> repositoryGrowth,
        List<RepoComparisonItem> repositoryComparison,
        List<MostActiveProject> mostActiveProjects
) {
    public record RepoGrowthPoint(String month, long repositoriesAdded, long cumulativeRepositories) {}

    public record RepoComparisonItem(
            Long repositoryId,
            String fullName,
            long commits,
            long pullRequests,
            long mergedPullRequests,
            long issues,
            long releases
    ) {}

    public record MostActiveProject(
            Long repositoryId,
            String fullName,
            String language,
            long totalActivityScore,
            long commits,
            long pullRequests,
            long issues
    ) {}
}

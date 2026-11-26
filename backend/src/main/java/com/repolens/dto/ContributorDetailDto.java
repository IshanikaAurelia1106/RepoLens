package com.repolens.dto;

import java.time.Instant;
import java.util.List;

public record ContributorDetailDto(
        ContributorDto contributor,
        List<RepoBreakdown> repositories,
        List<ContributionTrendPoint> contributionsOverTime,
        List<CommitDto> recentCommits
) {
    public record RepoBreakdown(
            Long repositoryId,
            String repositoryFullName,
            String language,
            int commitsCount,
            int pullRequestsCount,
            int issuesCount,
            Instant lastContributionAt
    ) {}

    public record ContributionTrendPoint(String date, long commits) {}
}

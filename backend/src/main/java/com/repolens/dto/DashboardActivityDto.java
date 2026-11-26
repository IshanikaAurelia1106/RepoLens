package com.repolens.dto;

import java.time.Instant;
import java.util.List;

public record DashboardActivityDto(
        List<ActivityPoint> timeline,
        List<LatestContribution> latestContributions,
        List<CommunityActivityItem> recentCommunityActivity
) {
    public record ActivityPoint(
            String date,
            long commits,
            long pullRequests,
            long issues
    ) {}

    public record LatestContribution(
            Long contributorId,
            String username,
            String fullName,
            String avatarUrl,
            String action,
            String repositoryFullName,
            Long repositoryId,
            Instant timestamp
    ) {}

    public record CommunityActivityItem(
            String type,
            String title,
            String repositoryFullName,
            Long repositoryId,
            String actorLogin,
            String actorAvatarUrl,
            String htmlUrl,
            Instant timestamp
    ) {}
}

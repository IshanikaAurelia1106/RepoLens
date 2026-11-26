package com.repolens.dto;

import java.util.List;

public record ContributorAnalyticsDto(
        String startDate,
        String endDate,
        long activeContributors,
        List<ContributorActivityItem> topContributors
) {
    public record ContributorActivityItem(
            Long contributorId,
            String username,
            String fullName,
            String avatarUrl,
            long commitsInRange,
            long prsInRange,
            long issuesInRange
    ) {}
}

package com.repolens.dto;

public record TopRepositoryDto(
        Long id,
        String name,
        String fullName,
        String language,
        long recentCommits,
        long totalCommits,
        int starsCount,
        int openIssuesCount,
        double activityRatio
) {}

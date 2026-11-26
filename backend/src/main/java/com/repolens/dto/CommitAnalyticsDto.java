package com.repolens.dto;

import java.util.List;

public record CommitAnalyticsDto(
        String startDate,
        String endDate,
        long totalCommits,
        List<DailyCommitCount> dailyTrend,
        List<MonthlyCommitCount> monthlyTrend,
        List<WeekdayCommitCount> byDayOfWeek
) {
    public record DailyCommitCount(String date, long commits) {}
    public record MonthlyCommitCount(String month, long commits) {}
    public record WeekdayCommitCount(String day, long commits) {}
}

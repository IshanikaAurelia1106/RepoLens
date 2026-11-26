package com.repolens.controller;

import com.repolens.dto.AnalyticsOverviewDto;
import com.repolens.dto.CommitAnalyticsDto;
import com.repolens.dto.ContributorAnalyticsDto;
import com.repolens.security.UserPrincipal;
import com.repolens.service.AnalyticsService;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/overview")
    public AnalyticsOverviewDto getOverview(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "30d") String range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return analyticsService.getOverview(principal.getUserId(), range, startDate, endDate);
    }

    @GetMapping("/commits")
    public CommitAnalyticsDto getCommits(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "30d") String range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return analyticsService.getCommitAnalytics(principal.getUserId(), range, startDate, endDate);
    }

    @GetMapping("/contributors")
    public ContributorAnalyticsDto getContributors(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "30d") String range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return analyticsService.getContributorAnalytics(principal.getUserId(), range, startDate, endDate);
    }
}

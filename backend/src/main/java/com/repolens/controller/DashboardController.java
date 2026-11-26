package com.repolens.controller;

import com.repolens.dto.DashboardActivityDto;
import com.repolens.dto.DashboardSummaryDto;
import com.repolens.dto.TopContributorDto;
import com.repolens.dto.TopRepositoryDto;
import com.repolens.security.UserPrincipal;
import com.repolens.service.DashboardService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    public DashboardSummaryDto getSummary(@AuthenticationPrincipal UserPrincipal principal) {
        return dashboardService.getSummary(principal.getUserId());
    }

    @GetMapping("/activity")
    public DashboardActivityDto getActivity(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "30") int days) {
        return dashboardService.getActivity(principal.getUserId(), days);
    }

    @GetMapping("/top-repositories")
    public List<TopRepositoryDto> getTopRepositories(@AuthenticationPrincipal UserPrincipal principal) {
        return dashboardService.getTopRepositories(principal.getUserId());
    }

    @GetMapping("/top-contributors")
    public List<TopContributorDto> getTopContributors(@AuthenticationPrincipal UserPrincipal principal) {
        return dashboardService.getTopContributors(principal.getUserId());
    }
}

package com.repolens.controller;

import com.repolens.dto.PagedResponse;
import com.repolens.dto.PullRequestDto;
import com.repolens.security.UserPrincipal;
import com.repolens.service.DeveloperActivityService;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/pull-requests")
public class PullRequestController {

    private final DeveloperActivityService activityService;

    public PullRequestController(DeveloperActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping
    public PagedResponse<PullRequestDto> listPullRequests(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean draft,
            @RequestParam(required = false) Long repositoryId,
            @RequestParam(required = false) String author,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return activityService.listPullRequests(
                principal.getUserId(), status, draft, repositoryId, author, search, page, size);
    }

    @GetMapping("/summary")
    public Map<String, Object> getSummary(@AuthenticationPrincipal UserPrincipal principal) {
        return activityService.getPullRequestSummary(principal.getUserId());
    }

    @GetMapping("/{id}")
    public PullRequestDto getPullRequest(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return activityService.getPullRequestDetail(principal.getUserId(), id);
    }
}

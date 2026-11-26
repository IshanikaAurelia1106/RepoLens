package com.repolens.controller;

import com.repolens.dto.IssueDto;
import com.repolens.dto.PagedResponse;
import com.repolens.security.UserPrincipal;
import com.repolens.service.DeveloperActivityService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/issues")
public class IssueController {

    private final DeveloperActivityService activityService;

    public IssueController(DeveloperActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping
    public PagedResponse<IssueDto> listIssues(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) Long repositoryId,
            @RequestParam(required = false) String label,
            @RequestParam(required = false) Boolean assignedToMe,
            @RequestParam(required = false) Boolean unassigned,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return activityService.listIssues(
                principal.getUserId(), state, repositoryId, label, assignedToMe, unassigned, search, page, size);
    }

    @GetMapping("/{id}")
    public IssueDto getIssue(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return activityService.getIssueDetail(principal.getUserId(), id);
    }
}

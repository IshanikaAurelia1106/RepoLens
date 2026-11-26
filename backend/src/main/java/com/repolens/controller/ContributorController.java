package com.repolens.controller;

import com.repolens.dto.ContributorDetailDto;
import com.repolens.dto.ContributorDto;
import com.repolens.dto.PagedResponse;
import com.repolens.security.UserPrincipal;
import com.repolens.service.DeveloperActivityService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/contributors")
public class ContributorController {

    private final DeveloperActivityService activityService;

    public ContributorController(DeveloperActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping
    public PagedResponse<ContributorDto> listContributors(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long repositoryId,
            @RequestParam(defaultValue = "commits") String sortBy,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return activityService.listContributors(principal.getUserId(), search, repositoryId, sortBy, page, size);
    }

    @GetMapping("/{id}")
    public ContributorDetailDto getContributorDetail(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return activityService.getContributorDetail(principal.getUserId(), id);
    }
}

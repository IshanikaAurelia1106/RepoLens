package com.repolens.controller;

import com.repolens.dto.PagedResponse;
import com.repolens.dto.ReleaseDto;
import com.repolens.security.UserPrincipal;
import com.repolens.service.DeveloperActivityService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/releases")
public class ReleaseController {

    private final DeveloperActivityService activityService;

    public ReleaseController(DeveloperActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping
    public PagedResponse<ReleaseDto> listReleases(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long repositoryId,
            @RequestParam(required = false) Boolean prerelease,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return activityService.listReleases(principal.getUserId(), repositoryId, prerelease, search, page, size);
    }
}

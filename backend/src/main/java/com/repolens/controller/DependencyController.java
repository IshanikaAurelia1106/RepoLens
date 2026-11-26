package com.repolens.controller;

import com.repolens.security.UserPrincipal;
import com.repolens.service.DeveloperActivityService;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dependencies")
public class DependencyController {

    private final DeveloperActivityService activityService;

    public DependencyController(DeveloperActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping
    public Map<String, Object> listDependencies(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long repositoryId,
            @RequestParam(required = false) String ecosystem,
            @RequestParam(required = false) String dependencyType,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return activityService.listDependencies(
                principal.getUserId(), repositoryId, ecosystem, dependencyType, search, page, size);
    }
}

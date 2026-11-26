package com.repolens.controller;

import com.repolens.dto.*;
import com.repolens.entity.RepositoryEntity;
import com.repolens.security.UserPrincipal;
import com.repolens.service.GithubSyncService;
import com.repolens.service.RepositoryQueryService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/repositories")
public class RepositoryController {

    private final RepositoryQueryService repositoryQueryService;
    private final GithubSyncService githubSyncService;

    public RepositoryController(
            RepositoryQueryService repositoryQueryService,
            GithubSyncService githubSyncService) {
        this.repositoryQueryService = repositoryQueryService;
        this.githubSyncService = githubSyncService;
    }

    @GetMapping
    public PagedResponse<RepositoryDto> listRepositories(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String owner,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) Boolean starred,
            @RequestParam(required = false) Boolean archived,
            @RequestParam(defaultValue = "activity") String sortBy,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return repositoryQueryService.listRepositories(
                principal.getUserId(), search, owner, language, starred, archived, sortBy, page, size);
    }

    @GetMapping("/filters")
    public Map<String, List<String>> getFilterOptions(@AuthenticationPrincipal UserPrincipal principal) {
        return repositoryQueryService.getFilterOptions(principal.getUserId());
    }

    @PostMapping
    public ResponseEntity<RepositoryDto> addRepository(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AddRepositoryRequest request) {
        RepositoryEntity saved = githubSyncService.addAndSyncRepository(principal.getUserId(), request.fullName());
        return ResponseEntity.status(HttpStatus.CREATED).body(repositoryQueryService.toDto(saved));
    }

    @GetMapping("/{id}")
    public RepositoryDetailDto getRepositoryDetail(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return repositoryQueryService.getRepositoryDetail(principal.getUserId(), id);
    }

    @PostMapping("/sync")
    public SyncResultDto syncAll(@AuthenticationPrincipal UserPrincipal principal) {
        return githubSyncService.syncAllForUser(principal.getUserId(), "MANUAL");
    }

    @PostMapping("/{id}/sync")
    public SyncResultDto syncRepository(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return githubSyncService.syncSingleRepository(principal.getUserId(), id);
    }

    @GetMapping("/{id}/commits")
    public PagedResponse<CommitDto> getRepositoryCommits(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return repositoryQueryService.getRepositoryCommits(principal.getUserId(), id, search, page, size);
    }

    @GetMapping("/{id}/contributors")
    public List<RepositoryDetailDto.ContributorSummary> getRepositoryContributors(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return repositoryQueryService.getRepositoryContributors(principal.getUserId(), id);
    }
}

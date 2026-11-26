package com.repolens.controller;

import com.repolens.dto.CommitDto;
import com.repolens.dto.PagedResponse;
import com.repolens.security.UserPrincipal;
import com.repolens.service.DeveloperActivityService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/commits")
public class CommitController {

    private final DeveloperActivityService activityService;

    public CommitController(DeveloperActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping
    public PagedResponse<CommitDto> listCommits(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long repositoryId,
            @RequestParam(required = false) Long contributorId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {

        Instant fromInstant = from != null ? from.atStartOfDay(ZoneOffset.UTC).toInstant() : null;
        Instant toInstant = to != null ? to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant() : null;

        return activityService.listCommits(
                principal.getUserId(), repositoryId, contributorId, search, fromInstant, toInstant, page, size);
    }
}

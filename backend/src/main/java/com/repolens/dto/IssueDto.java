package com.repolens.dto;

import java.time.Instant;
import java.util.List;

public record IssueDto(
        Long id,
        Long repositoryId,
        String repositoryFullName,
        int issueNumber,
        String title,
        String body,
        String state,
        String authorLogin,
        String authorAvatarUrl,
        List<String> assignees,
        List<LabelDto> labels,
        int commentsCount,
        String htmlUrl,
        Instant createdAt,
        Instant updatedAt,
        Instant closedAt
) {
    public record LabelDto(String name, String color) {}
}

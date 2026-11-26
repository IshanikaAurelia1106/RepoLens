package com.repolens.dto;

import java.time.Instant;

public record NotificationDto(
        Long id,
        Long repositoryId,
        String repositoryFullName,
        String type,
        String severity,
        String title,
        String message,
        String linkUrl,
        boolean read,
        Instant createdAt
) {}

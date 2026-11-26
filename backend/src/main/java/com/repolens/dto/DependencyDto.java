package com.repolens.dto;

public record DependencyDto(
        Long id,
        Long repositoryId,
        String repositoryFullName,
        String packageName,
        String versionSpec,
        String ecosystem,
        String manifestPath,
        String dependencyType,
        String vulnerabilityStatus,
        String vulnerabilitySummary
) {}

package com.repolens.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record AddRepositoryRequest(
        @NotBlank(message = "Repository full name (owner/repo) is required")
        @Pattern(regexp = "^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$", message = "Must be in 'owner/repository' format")
        String fullName
) {}

package com.repolens.dto;

import java.time.Instant;

public record AuthConfigDto(
        boolean oauthConfigured,
        boolean demoModeEnabled,
        String githubAuthorizeEndpoint,
        String redirectUri
) {}

package com.repolens.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

public record UpdateSettingsRequest(
        Boolean autoSyncEnabled,
        @Min(value = 5, message = "Sync interval must be at least 5 minutes")
        @Max(value = 1440, message = "Sync interval must not exceed 1440 minutes (24 hours)")
        Integer syncIntervalMinutes,
        Boolean notifySyncComplete,
        Boolean notifySyncFailed,
        Boolean notifyNewActivity,
        Boolean notifyNewReleases,
        Boolean notifyIssuesPrs,
        @Pattern(regexp = "^(light|warm|dark)$", message = "Theme must be light, warm, or dark")
        String themePreference
) {}

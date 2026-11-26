package com.repolens.dto;

import java.time.Instant;
import java.util.List;

public record SettingsDto(
        String username,
        String displayName,
        String email,
        String avatarUrl,
        boolean demo,
        boolean githubConnected,
        String githubLogin,
        String githubProfileUrl,
        String tokenScope,
        Instant connectedAt,
        Instant lastSyncAt,
        String lastSyncStatus,
        String lastSyncMessage,
        Integer rateLimitRemaining,
        Instant rateLimitResetAt,
        boolean autoSyncEnabled,
        int syncIntervalMinutes,
        boolean notifySyncComplete,
        boolean notifySyncFailed,
        boolean notifyNewActivity,
        boolean notifyNewReleases,
        boolean notifyIssuesPrs,
        String themePreference,
        DatabaseInfo databaseInfo,
        List<SyncLogDto> recentSyncLogs
) {
    public record DatabaseInfo(
            boolean connected,
            String engine,
            String databaseName,
            String host
    ) {}
}

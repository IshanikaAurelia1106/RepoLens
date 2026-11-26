package com.repolens.service;

import com.repolens.dto.SettingsDto;
import com.repolens.dto.SettingsDto.DatabaseInfo;
import com.repolens.dto.SyncLogDto;
import com.repolens.dto.UpdateSettingsRequest;
import com.repolens.entity.GithubAccount;
import com.repolens.entity.SynchronizationLog;
import com.repolens.entity.User;
import com.repolens.exception.ResourceNotFoundException;
import com.repolens.repository.GithubAccountRepository;
import com.repolens.repository.SynchronizationLogRepository;
import com.repolens.repository.UserRepository;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingsService {

    private final UserRepository userRepository;
    private final GithubAccountRepository githubAccountRepository;
    private final SynchronizationLogRepository syncLogRepository;
    private final DataSource dataSource;

    public SettingsService(
            UserRepository userRepository,
            GithubAccountRepository githubAccountRepository,
            SynchronizationLogRepository syncLogRepository,
            DataSource dataSource) {
        this.userRepository = userRepository;
        this.githubAccountRepository = githubAccountRepository;
        this.syncLogRepository = syncLogRepository;
        this.dataSource = dataSource;
    }

    @Transactional(readOnly = true)
    public SettingsDto getSettings(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        Optional<GithubAccount> ghOpt = githubAccountRepository.findByUserId(userId);
        GithubAccount gh = ghOpt.orElse(null);

        List<SyncLogDto> logs = syncLogRepository.findTop20ByUserIdOrderByStartedAtDesc(userId).stream()
                .map(this::toSyncLogDto)
                .toList();

        return new SettingsDto(
                user.getUsername(),
                user.getDisplayName(),
                user.getEmail(),
                user.getAvatarUrl(),
                user.isDemo(),
                gh != null,
                gh != null ? gh.getLogin() : null,
                gh != null ? gh.getProfileUrl() : null,
                gh != null ? gh.getTokenScope() : null,
                gh != null ? gh.getConnectedAt() : null,
                gh != null ? gh.getLastSyncAt() : null,
                gh != null ? gh.getLastSyncStatus() : "NEVER",
                gh != null ? gh.getLastSyncMessage() : null,
                gh != null ? gh.getRateLimitRemaining() : null,
                gh != null ? gh.getRateLimitResetAt() : null,
                user.isAutoSyncEnabled(),
                user.getSyncIntervalMinutes(),
                user.isNotifySyncComplete(),
                user.isNotifySyncFailed(),
                user.isNotifyNewActivity(),
                user.isNotifyNewReleases(),
                user.isNotifyIssuesPrs(),
                user.getThemePreference(),
                readDatabaseInfo(),
                logs
        );
    }

    @Transactional
    public SettingsDto updateSettings(Long userId, UpdateSettingsRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (req.autoSyncEnabled() != null) {
            user.setAutoSyncEnabled(req.autoSyncEnabled());
        }
        if (req.syncIntervalMinutes() != null) {
            user.setSyncIntervalMinutes(req.syncIntervalMinutes());
        }
        if (req.notifySyncComplete() != null) {
            user.setNotifySyncComplete(req.notifySyncComplete());
        }
        if (req.notifySyncFailed() != null) {
            user.setNotifySyncFailed(req.notifySyncFailed());
        }
        if (req.notifyNewActivity() != null) {
            user.setNotifyNewActivity(req.notifyNewActivity());
        }
        if (req.notifyNewReleases() != null) {
            user.setNotifyNewReleases(req.notifyNewReleases());
        }
        if (req.notifyIssuesPrs() != null) {
            user.setNotifyIssuesPrs(req.notifyIssuesPrs());
        }
        if (req.themePreference() != null) {
            user.setThemePreference(req.themePreference());
        }
        userRepository.save(user);
        return getSettings(userId);
    }

    private DatabaseInfo readDatabaseInfo() {
        try (Connection conn = dataSource.getConnection()) {
            boolean connected = conn.isValid(2);
            DatabaseMetaData meta = conn.getMetaData();
            String engine = meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion();
            String catalog = conn.getCatalog();
            String url = meta.getURL();
            String host = extractHost(url);
            return new DatabaseInfo(connected, engine, catalog != null ? catalog : "repolens", host);
        } catch (Exception ex) {
            return new DatabaseInfo(false, "MySQL (Unavailable)", "repolens", "disconnected");
        }
    }

    private String extractHost(String jdbcUrl) {
        if (jdbcUrl == null) {
            return "unknown";
        }
        int idx = jdbcUrl.indexOf("://");
        if (idx < 0) {
            return "embedded";
        }
        String rest = jdbcUrl.substring(idx + 3);
        int slash = rest.indexOf('/');
        return slash > 0 ? rest.substring(0, slash) : rest;
    }

    private SyncLogDto toSyncLogDto(SynchronizationLog l) {
        return new SyncLogDto(
                l.getId(),
                l.getRepository() != null ? l.getRepository().getId() : null,
                l.getRepository() != null ? l.getRepository().getFullName() : null,
                l.getSyncType(),
                l.getStatus(),
                l.getReposSynced(),
                l.getCommitsSynced(),
                l.getIssuesSynced(),
                l.getPrsSynced(),
                l.getReleasesSynced(),
                l.getErrorMessage(),
                l.getStartedAt(),
                l.getCompletedAt()
        );
    }
}

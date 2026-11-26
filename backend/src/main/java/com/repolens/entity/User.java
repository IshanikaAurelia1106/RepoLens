package com.repolens.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class User extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "username", nullable = false, unique = true, length = 100)
    private String username;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "display_name", length = 200)
    private String displayName;

    @Column(name = "avatar_url", length = 500)
    private String avatarUrl;

    @Column(name = "role", nullable = false, length = 50)
    private String role = "USER";

    @Column(name = "is_demo", nullable = false)
    private boolean demo = false;

    @Column(name = "auto_sync_enabled", nullable = false)
    private boolean autoSyncEnabled = true;

    @Column(name = "sync_interval_minutes", nullable = false)
    private int syncIntervalMinutes = 60;

    @Column(name = "notify_sync_complete", nullable = false)
    private boolean notifySyncComplete = true;

    @Column(name = "notify_sync_failed", nullable = false)
    private boolean notifySyncFailed = true;

    @Column(name = "notify_new_activity", nullable = false)
    private boolean notifyNewActivity = true;

    @Column(name = "notify_new_releases", nullable = false)
    private boolean notifyNewReleases = true;

    @Column(name = "notify_issues_prs", nullable = false)
    private boolean notifyIssuesPrs = true;

    @Column(name = "theme_preference", nullable = false, length = 20)
    private String themePreference = "light";

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public boolean isDemo() {
        return demo;
    }

    public void setDemo(boolean demo) {
        this.demo = demo;
    }

    public boolean isAutoSyncEnabled() {
        return autoSyncEnabled;
    }

    public void setAutoSyncEnabled(boolean autoSyncEnabled) {
        this.autoSyncEnabled = autoSyncEnabled;
    }

    public int getSyncIntervalMinutes() {
        return syncIntervalMinutes;
    }

    public void setSyncIntervalMinutes(int syncIntervalMinutes) {
        this.syncIntervalMinutes = syncIntervalMinutes;
    }

    public boolean isNotifySyncComplete() {
        return notifySyncComplete;
    }

    public void setNotifySyncComplete(boolean notifySyncComplete) {
        this.notifySyncComplete = notifySyncComplete;
    }

    public boolean isNotifySyncFailed() {
        return notifySyncFailed;
    }

    public void setNotifySyncFailed(boolean notifySyncFailed) {
        this.notifySyncFailed = notifySyncFailed;
    }

    public boolean isNotifyNewActivity() {
        return notifyNewActivity;
    }

    public void setNotifyNewActivity(boolean notifyNewActivity) {
        this.notifyNewActivity = notifyNewActivity;
    }

    public boolean isNotifyNewReleases() {
        return notifyNewReleases;
    }

    public void setNotifyNewReleases(boolean notifyNewReleases) {
        this.notifyNewReleases = notifyNewReleases;
    }

    public boolean isNotifyIssuesPrs() {
        return notifyIssuesPrs;
    }

    public void setNotifyIssuesPrs(boolean notifyIssuesPrs) {
        this.notifyIssuesPrs = notifyIssuesPrs;
    }

    public String getThemePreference() {
        return themePreference;
    }

    public void setThemePreference(String themePreference) {
        this.themePreference = themePreference;
    }
}

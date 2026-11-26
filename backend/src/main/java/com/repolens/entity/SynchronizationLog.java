package com.repolens.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "synchronization_logs")
public class SynchronizationLog extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "repository_id")
    private RepositoryEntity repository;

    @Column(name = "sync_type", nullable = false, length = 40)
    private String syncType;

    @Column(name = "status", nullable = false, length = 40)
    private String status;

    @Column(name = "repos_synced", nullable = false)
    private int reposSynced = 0;

    @Column(name = "commits_synced", nullable = false)
    private int commitsSynced = 0;

    @Column(name = "issues_synced", nullable = false)
    private int issuesSynced = 0;

    @Column(name = "prs_synced", nullable = false)
    private int prsSynced = 0;

    @Column(name = "releases_synced", nullable = false)
    private int releasesSynced = 0;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "completed_at")
    private Instant completedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public RepositoryEntity getRepository() {
        return repository;
    }

    public void setRepository(RepositoryEntity repository) {
        this.repository = repository;
    }

    public String getSyncType() {
        return syncType;
    }

    public void setSyncType(String syncType) {
        this.syncType = syncType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getReposSynced() {
        return reposSynced;
    }

    public void setReposSynced(int reposSynced) {
        this.reposSynced = reposSynced;
    }

    public int getCommitsSynced() {
        return commitsSynced;
    }

    public void setCommitsSynced(int commitsSynced) {
        this.commitsSynced = commitsSynced;
    }

    public int getIssuesSynced() {
        return issuesSynced;
    }

    public void setIssuesSynced(int issuesSynced) {
        this.issuesSynced = issuesSynced;
    }

    public int getPrsSynced() {
        return prsSynced;
    }

    public void setPrsSynced(int prsSynced) {
        this.prsSynced = prsSynced;
    }

    public int getReleasesSynced() {
        return releasesSynced;
    }

    public void setReleasesSynced(int releasesSynced) {
        this.releasesSynced = releasesSynced;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }
}

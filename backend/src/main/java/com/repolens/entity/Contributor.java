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
@Table(name = "contributors")
public class Contributor extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "github_user_id")
    private Long githubUserId;

    @Column(name = "username", nullable = false, length = 150)
    private String username;

    @Column(name = "full_name", length = 255)
    private String fullName;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "avatar_url", length = 500)
    private String avatarUrl;

    @Column(name = "profile_url", length = 500)
    private String profileUrl;

    @Column(name = "total_commits", nullable = false)
    private int totalCommits = 0;

    @Column(name = "total_pull_requests", nullable = false)
    private int totalPullRequests = 0;

    @Column(name = "total_issues_created", nullable = false)
    private int totalIssuesCreated = 0;

    @Column(name = "last_contribution_at")
    private Instant lastContributionAt;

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

    public Long getGithubUserId() {
        return githubUserId;
    }

    public void setGithubUserId(Long githubUserId) {
        this.githubUserId = githubUserId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public String getProfileUrl() {
        return profileUrl;
    }

    public void setProfileUrl(String profileUrl) {
        this.profileUrl = profileUrl;
    }

    public int getTotalCommits() {
        return totalCommits;
    }

    public void setTotalCommits(int totalCommits) {
        this.totalCommits = totalCommits;
    }

    public int getTotalPullRequests() {
        return totalPullRequests;
    }

    public void setTotalPullRequests(int totalPullRequests) {
        this.totalPullRequests = totalPullRequests;
    }

    public int getTotalIssuesCreated() {
        return totalIssuesCreated;
    }

    public void setTotalIssuesCreated(int totalIssuesCreated) {
        this.totalIssuesCreated = totalIssuesCreated;
    }

    public Instant getLastContributionAt() {
        return lastContributionAt;
    }

    public void setLastContributionAt(Instant lastContributionAt) {
        this.lastContributionAt = lastContributionAt;
    }
}

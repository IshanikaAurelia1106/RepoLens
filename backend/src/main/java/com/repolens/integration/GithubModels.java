package com.repolens.integration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class GithubModels {

    private GithubModels() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OAuthTokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("token_type") String tokenType,
            String scope,
            String error,
            @JsonProperty("error_description") String errorDescription
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GithubUser(
            Long id,
            String login,
            String name,
            String email,
            @JsonProperty("avatar_url") String avatarUrl,
            @JsonProperty("html_url") String htmlUrl
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GithubEmail(
            String email,
            boolean primary,
            boolean verified
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GithubRepository(
            Long id,
            String name,
            @JsonProperty("full_name") String fullName,
            GithubUser owner,
            String description,
            @JsonProperty("html_url") String htmlUrl,
            @JsonProperty("default_branch") String defaultBranch,
            String language,
            @JsonProperty("stargazers_count") int stargazersCount,
            @JsonProperty("forks_count") int forksCount,
            @JsonProperty("watchers_count") int watchersCount,
            @JsonProperty("open_issues_count") int openIssuesCount,
            @JsonProperty("private") boolean isPrivate,
            boolean archived,
            boolean fork,
            @JsonProperty("pushed_at") Instant pushedAt,
            @JsonProperty("created_at") Instant createdAt,
            @JsonProperty("updated_at") Instant updatedAt
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GithubContributor(
            Long id,
            String login,
            @JsonProperty("avatar_url") String avatarUrl,
            @JsonProperty("html_url") String htmlUrl,
            int contributions,
            String type
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GithubCommitItem(
            String sha,
            @JsonProperty("html_url") String htmlUrl,
            CommitDetail commit,
            GithubUser author
    ) {
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record CommitDetail(
                String message,
                CommitAuthor author
        ) {}

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record CommitAuthor(
                String name,
                String email,
                Instant date
        ) {}
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GithubIssue(
            Long id,
            int number,
            String title,
            String body,
            String state,
            GithubUser user,
            List<GithubUser> assignees,
            List<GithubLabel> labels,
            int comments,
            @JsonProperty("html_url") String htmlUrl,
            @JsonProperty("created_at") Instant createdAt,
            @JsonProperty("updated_at") Instant updatedAt,
            @JsonProperty("closed_at") Instant closedAt,
            @JsonProperty("pull_request") Object pullRequest
    ) {
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record GithubLabel(String name, String color) {}
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GithubPullRequest(
            Long id,
            int number,
            String title,
            String body,
            String state,
            boolean draft,
            GithubUser user,
            BranchRef head,
            BranchRef base,
            @JsonProperty("html_url") String htmlUrl,
            @JsonProperty("created_at") Instant createdAt,
            @JsonProperty("updated_at") Instant updatedAt,
            @JsonProperty("closed_at") Instant closedAt,
            @JsonProperty("merged_at") Instant mergedAt
    ) {
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record BranchRef(String ref) {}
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GithubReview(
            Long id,
            String state,
            @JsonProperty("submitted_at") Instant submittedAt
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GithubRelease(
            Long id,
            String name,
            @JsonProperty("tag_name") String tagName,
            GithubUser author,
            String body,
            boolean draft,
            boolean prerelease,
            @JsonProperty("html_url") String htmlUrl,
            @JsonProperty("published_at") Instant publishedAt,
            @JsonProperty("created_at") Instant createdAt
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GithubContentFile(
            String name,
            String path,
            String content,
            String encoding
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SbomWrapper(
            SbomDocument sbom
    ) {
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record SbomDocument(
                List<SbomPackage> packages
        ) {}

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record SbomPackage(
                String name,
                String versionInfo,
                @JsonProperty("externalRefs") List<Map<String, Object>> externalRefs
        ) {}
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DependabotAlert(
            int number,
            String state,
            DependencyRef dependency,
            @JsonProperty("security_advisory") SecurityAdvisory securityAdvisory
    ) {
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record DependencyRef(
                @JsonProperty("package") PackageRef pkg,
                @JsonProperty("manifest_path") String manifestPath
        ) {}

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record PackageRef(String ecosystem, String name) {}

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record SecurityAdvisory(String severity, String summary) {}
    }

    public record RateLimitSnapshot(Integer remaining, Instant resetAt) {}
}

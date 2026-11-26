package com.repolens.service;

import com.repolens.dto.SyncResultDto;
import com.repolens.entity.GithubAccount;
import com.repolens.entity.User;
import com.repolens.integration.GithubApiClient;
import com.repolens.integration.GithubModels.*;
import com.repolens.repository.*;
import com.repolens.security.TokenEncryptionService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class GithubSyncServiceTest {

    @Autowired
    private GithubSyncService syncService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private GithubAccountRepository githubAccountRepository;
    @Autowired
    private TokenEncryptionService tokenEncryptionService;
    @Autowired
    private RepositoryJpaRepository repositoryJpaRepository;
    @Autowired
    private CommitRepository commitRepository;
    @Autowired
    private IssueRepository issueRepository;
    @Autowired
    private PullRequestRepository pullRequestRepository;

    @MockBean
    private GithubApiClient githubApiClient;

    @Test
    void syncAllForUserPersistsRepositoriesCommitsIssuesAndPrs() {
        User user = new User();
        user.setUsername("sync-tester");
        user.setDisplayName("Sync Tester");
        user.setDemo(false);
        user = userRepository.save(user);

        GithubAccount account = new GithubAccount();
        account.setUser(user);
        account.setGithubUserId(55501L);
        account.setLogin("sync-tester");
        account.setAccessTokenEncrypted(tokenEncryptionService.encrypt("gho_mock_valid_token"));
        githubAccountRepository.save(account);

        GithubUser owner = new GithubUser(55501L, "sync-tester", "Sync Tester", null, "https://img/u.png", "https://github.com/sync-tester");
        GithubRepository ghRepo = new GithubRepository(
                77701L, "analytics-engine", "sync-tester/analytics-engine", owner,
                "Telemetry backend", "https://github.com/sync-tester/analytics-engine",
                "main", "Java", 12, 3, 5, 1, false, false, false,
                Instant.now(), Instant.now().minusSeconds(86400), Instant.now());

        when(githubApiClient.fetchAccessibleRepositories(anyString(), any())).thenReturn(List.of(ghRepo));
        when(githubApiClient.fetchStarredRepositories(anyString(), any())).thenReturn(List.of(ghRepo));
        when(githubApiClient.fetchContributors(anyString(), eq("sync-tester/analytics-engine"), any()))
                .thenReturn(List.of(new GithubContributor(55501L, "sync-tester", "https://img/u.png", "https://github.com/sync-tester", 5, "User")));
        when(githubApiClient.fetchCommits(anyString(), eq("sync-tester/analytics-engine"), eq("main"), any()))
                .thenReturn(List.of(new GithubCommitItem("abc123456789", "https://github.com/commit/abc",
                        new GithubCommitItem.CommitDetail("feat: initial sync",
                                new GithubCommitItem.CommitAuthor("Sync Tester", "sync@test.dev", Instant.now())),
                        owner)));
        when(githubApiClient.fetchIssues(anyString(), eq("sync-tester/analytics-engine"), any()))
                .thenReturn(List.of(new GithubIssue(901L, 1, "Track rate limits", "Details", "open", owner,
                        List.of(owner), List.of(new GithubIssue.GithubLabel("bug", "d73a4a")),
                        2, "https://github.com/issues/1", Instant.now(), Instant.now(), null, null)));
        when(githubApiClient.fetchPullRequests(anyString(), eq("sync-tester/analytics-engine"), any()))
                .thenReturn(List.of(new GithubPullRequest(902L, 2, "feat: add flyway", "PR body", "closed",
                        false, owner, new GithubPullRequest.BranchRef("feat/flyway"), new GithubPullRequest.BranchRef("main"),
                        "https://github.com/pull/2", Instant.now().minusSeconds(3600), Instant.now(), Instant.now(), Instant.now())));
        when(githubApiClient.fetchLatestRelease(anyString(), eq("sync-tester/analytics-engine"), any()))
                .thenReturn(Optional.empty());
        when(githubApiClient.fetchReleases(anyString(), eq("sync-tester/analytics-engine"), any()))
                .thenReturn(List.of());
        when(githubApiClient.fetchSbom(anyString(), eq("sync-tester/analytics-engine"), any()))
                .thenReturn(Optional.empty());
        when(githubApiClient.fetchFileContent(anyString(), eq("sync-tester/analytics-engine"), anyString(), any()))
                .thenReturn(Optional.empty());

        SyncResultDto result = syncService.syncAllForUser(user.getId(), "MANUAL");

        assertThat(result.status()).isEqualTo("COMPLETED");
        assertThat(result.reposSynced()).isEqualTo(1);
        assertThat(result.commitsSynced()).isEqualTo(1);
        assertThat(result.issuesSynced()).isEqualTo(1);
        assertThat(result.prsSynced()).isEqualTo(1);

        assertThat(repositoryJpaRepository.countByUserId(user.getId())).isEqualTo(1);
        assertThat(commitRepository.countByRepositoryUserId(user.getId())).isEqualTo(1);
        assertThat(issueRepository.countByRepositoryUserId(user.getId())).isEqualTo(1);
        assertThat(pullRequestRepository.countByRepositoryUserIdAndMergedTrue(user.getId())).isEqualTo(1);
    }
}

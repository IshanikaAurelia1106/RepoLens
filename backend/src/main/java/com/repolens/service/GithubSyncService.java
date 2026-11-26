package com.repolens.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.repolens.dto.SyncResultDto;
import com.repolens.entity.*;
import com.repolens.exception.ApiException;
import com.repolens.exception.GithubIntegrationException;
import com.repolens.exception.ResourceNotFoundException;
import com.repolens.integration.GithubApiClient;
import com.repolens.integration.GithubModels.*;
import com.repolens.repository.*;
import com.repolens.security.TokenEncryptionService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GithubSyncService {

    private static final Logger log = LoggerFactory.getLogger(GithubSyncService.class);
    private static final List<String> MANIFEST_FILES = List.of(
            "package.json", "pom.xml", "requirements.txt", "go.mod", "Cargo.toml"
    );

    private final UserRepository userRepository;
    private final GithubAccountRepository githubAccountRepository;
    private final RepositoryJpaRepository repositoryJpaRepository;
    private final ContributorRepository contributorRepository;
    private final RepositoryContributorRepository repositoryContributorRepository;
    private final CommitRepository commitRepository;
    private final IssueRepository issueRepository;
    private final PullRequestRepository pullRequestRepository;
    private final ReleaseRepository releaseRepository;
    private final DependencyRepository dependencyRepository;
    private final SynchronizationLogRepository syncLogRepository;
    private final GithubApiClient githubApiClient;
    private final TokenEncryptionService tokenEncryptionService;
    private final DependencyParserService dependencyParserService;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    private final Set<Long> activeSyncUsers = ConcurrentHashMap.newKeySet();

    public GithubSyncService(
            UserRepository userRepository,
            GithubAccountRepository githubAccountRepository,
            RepositoryJpaRepository repositoryJpaRepository,
            ContributorRepository contributorRepository,
            RepositoryContributorRepository repositoryContributorRepository,
            CommitRepository commitRepository,
            IssueRepository issueRepository,
            PullRequestRepository pullRequestRepository,
            ReleaseRepository releaseRepository,
            DependencyRepository dependencyRepository,
            SynchronizationLogRepository syncLogRepository,
            GithubApiClient githubApiClient,
            TokenEncryptionService tokenEncryptionService,
            DependencyParserService dependencyParserService,
            NotificationService notificationService,
            ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.githubAccountRepository = githubAccountRepository;
        this.repositoryJpaRepository = repositoryJpaRepository;
        this.contributorRepository = contributorRepository;
        this.repositoryContributorRepository = repositoryContributorRepository;
        this.commitRepository = commitRepository;
        this.issueRepository = issueRepository;
        this.pullRequestRepository = pullRequestRepository;
        this.releaseRepository = releaseRepository;
        this.dependencyRepository = dependencyRepository;
        this.syncLogRepository = syncLogRepository;
        this.githubApiClient = githubApiClient;
        this.tokenEncryptionService = tokenEncryptionService;
        this.dependencyParserService = dependencyParserService;
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${app.sync-poll-ms:300000}", initialDelayString = "120000")
    public void runScheduledSync() {
        List<User> autoSyncUsers = userRepository.findByAutoSyncEnabledTrueAndDemoFalse();
        Instant now = Instant.now();
        for (User user : autoSyncUsers) {
            Optional<GithubAccount> accountOpt = githubAccountRepository.findByUserId(user.getId());
            if (accountOpt.isEmpty()) {
                continue;
            }
            GithubAccount account = accountOpt.get();
            Instant lastSync = account.getLastSyncAt();
            int intervalMinutes = Math.max(5, user.getSyncIntervalMinutes());
            boolean due = lastSync == null || lastSync.plus(intervalMinutes, ChronoUnit.MINUTES).isBefore(now);
            if (due) {
                try {
                    log.info("Triggering scheduled GitHub sync for user {}", user.getUsername());
                    syncAllForUser(user.getId(), "SCHEDULED");
                } catch (Exception ex) {
                    log.warn("Scheduled sync failed for user {}: {}", user.getUsername(), ex.getMessage());
                }
            }
        }
    }

    @Transactional
    public SyncResultDto syncAllForUser(Long userId, String syncType) {
        if (!activeSyncUsers.add(userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "SYNC_IN_PROGRESS",
                    "A synchronization job is already running for this account.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (user.isDemo()) {
            activeSyncUsers.remove(userId);
            throw new ApiException(HttpStatus.BAD_REQUEST, "DEMO_MODE_SYNC_DISABLED",
                    "Live GitHub synchronization is unavailable in Development Demo Mode. Connect a real GitHub account to sync.");
        }

        GithubAccount account = githubAccountRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.PRECONDITION_REQUIRED, "GITHUB_NOT_CONNECTED",
                        "No GitHub account is connected. Connect your GitHub account first."));

        SynchronizationLog syncLog = new SynchronizationLog();
        syncLog.setUser(user);
        syncLog.setSyncType(syncType);
        syncLog.setStatus("RUNNING");
        syncLog.setStartedAt(Instant.now());
        syncLog = syncLogRepository.save(syncLog);

        AtomicReference<RateLimitSnapshot> rateRef = new AtomicReference<>();
        String accessToken = tokenEncryptionService.decrypt(account.getAccessTokenEncrypted());

        int reposSynced = 0;
        int commitsSynced = 0;
        int issuesSynced = 0;
        int prsSynced = 0;
        int releasesSynced = 0;
        List<String> repoErrors = new ArrayList<>();

        try {
            List<GithubRepository> ghRepos = githubApiClient.fetchAccessibleRepositories(accessToken, rateRef);
            Set<Long> starredIds = new HashSet<>();
            try {
                for (GithubRepository starred : githubApiClient.fetchStarredRepositories(accessToken, rateRef)) {
                    starredIds.add(starred.id());
                }
            } catch (Exception ex) {
                log.debug("Could not fetch starred repositories: {}", ex.getMessage());
            }

            // Cap deep per-repo sync to 25 most recently updated repos per full sync to protect rate limits
            int deepLimit = 25;
            for (int idx = 0; idx < ghRepos.size(); idx++) {
                GithubRepository ghRepo = ghRepos.get(idx);
                RepositoryEntity repoEntity = upsertRepository(user, ghRepo, starredIds.contains(ghRepo.id()));
                reposSynced++;

                if (idx < deepLimit) {
                    try {
                        RepoSyncCounts counts = syncRepositoryContents(user, repoEntity, accessToken, rateRef);
                        commitsSynced += counts.commits();
                        issuesSynced += counts.issues();
                        prsSynced += counts.prs();
                        releasesSynced += counts.releases();
                    } catch (GithubIntegrationException ex) {
                        if ("GITHUB_RATE_LIMIT_EXCEEDED".equals(ex.getCode()) || "GITHUB_TOKEN_INVALID".equals(ex.getCode())) {
                            throw ex;
                        }
                        repoEntity.setSyncStatus("PARTIAL");
                        repositoryJpaRepository.save(repoEntity);
                        repoErrors.add(ghRepo.fullName() + ": " + ex.getMessage());
                    }
                }
            }

            recalculateContributorTotals(userId);

            Instant completedAt = Instant.now();
            String finalStatus = repoErrors.isEmpty() ? "COMPLETED" : "PARTIAL";
            String message = repoErrors.isEmpty()
                    ? String.format("Synchronized %d repositories, %d commits, %d issues, %d PRs, and %d releases.",
                            reposSynced, commitsSynced, issuesSynced, prsSynced, releasesSynced)
                    : "Completed with partial errors: " + String.join("; ", repoErrors.subList(0, Math.min(3, repoErrors.size())));

            syncLog.setStatus(finalStatus);
            syncLog.setReposSynced(reposSynced);
            syncLog.setCommitsSynced(commitsSynced);
            syncLog.setIssuesSynced(issuesSynced);
            syncLog.setPrsSynced(prsSynced);
            syncLog.setReleasesSynced(releasesSynced);
            syncLog.setErrorMessage(repoErrors.isEmpty() ? null : String.join("\n", repoErrors));
            syncLog.setCompletedAt(completedAt);
            syncLogRepository.save(syncLog);

            updateAccountSyncState(account, rateRef.get(), finalStatus, message, completedAt);
            notificationService.createNotification(
                    user, null, "SYNC_COMPLETED", "SUCCESS",
                    "GitHub synchronization " + finalStatus.toLowerCase(),
                    message, "#/repositories");

            return toSyncResultDto(syncLog, message);
        } catch (Exception ex) {
            Instant failedAt = Instant.now();
            String errMsg = ex.getMessage() != null ? ex.getMessage() : "Synchronization failed.";
            syncLog.setStatus("FAILED");
            syncLog.setReposSynced(reposSynced);
            syncLog.setCommitsSynced(commitsSynced);
            syncLog.setIssuesSynced(issuesSynced);
            syncLog.setPrsSynced(prsSynced);
            syncLog.setReleasesSynced(releasesSynced);
            syncLog.setErrorMessage(errMsg);
            syncLog.setCompletedAt(failedAt);
            syncLogRepository.save(syncLog);

            updateAccountSyncState(account, rateRef.get(), "FAILED", errMsg, failedAt);
            notificationService.createNotification(
                    user, null, "SYNC_FAILED", "ERROR",
                    "GitHub synchronization failed",
                    errMsg, "#/settings");

            if (ex instanceof ApiException apiEx) {
                throw apiEx;
            }
            throw new GithubIntegrationException(HttpStatus.BAD_GATEWAY, "SYNC_FAILED", errMsg, ex);
        } finally {
            activeSyncUsers.remove(userId);
        }
    }

    @Transactional
    public SyncResultDto syncSingleRepository(Long userId, Long repositoryId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        if (user.isDemo()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DEMO_MODE_SYNC_DISABLED",
                    "Live GitHub synchronization is unavailable in Development Demo Mode.");
        }
        RepositoryEntity repo = repositoryJpaRepository.findByIdAndUserId(repositoryId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Repository not found."));
        GithubAccount account = githubAccountRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.PRECONDITION_REQUIRED, "GITHUB_NOT_CONNECTED",
                        "No GitHub account connected."));

        SynchronizationLog syncLog = new SynchronizationLog();
        syncLog.setUser(user);
        syncLog.setRepository(repo);
        syncLog.setSyncType("REPOSITORY");
        syncLog.setStatus("RUNNING");
        syncLog.setStartedAt(Instant.now());
        syncLog = syncLogRepository.save(syncLog);

        AtomicReference<RateLimitSnapshot> rateRef = new AtomicReference<>();
        String token = tokenEncryptionService.decrypt(account.getAccessTokenEncrypted());
        try {
            GithubRepository ghRepo = githubApiClient.fetchRepository(token, repo.getFullName(), rateRef);
            repo = upsertRepository(user, ghRepo, repo.isStarred());
            RepoSyncCounts counts = syncRepositoryContents(user, repo, token, rateRef);
            recalculateContributorTotals(userId);

            Instant completedAt = Instant.now();
            String msg = String.format("Synchronized %s (%d commits, %d issues, %d PRs, %d releases).",
                    repo.getFullName(), counts.commits(), counts.issues(), counts.prs(), counts.releases());

            syncLog.setStatus("COMPLETED");
            syncLog.setReposSynced(1);
            syncLog.setCommitsSynced(counts.commits());
            syncLog.setIssuesSynced(counts.issues());
            syncLog.setPrsSynced(counts.prs());
            syncLog.setReleasesSynced(counts.releases());
            syncLog.setCompletedAt(completedAt);
            syncLogRepository.save(syncLog);

            updateAccountSyncState(account, rateRef.get(), "COMPLETED", msg, completedAt);
            notificationService.createNotification(
                    user, repo, "SYNC_COMPLETED", "SUCCESS",
                    "Repository synchronized: " + repo.getFullName(),
                    msg, "#/repositories/" + repo.getId());
            return toSyncResultDto(syncLog, msg);
        } catch (Exception ex) {
            Instant failedAt = Instant.now();
            String errMsg = ex.getMessage() != null ? ex.getMessage() : "Repository sync failed.";
            syncLog.setStatus("FAILED");
            syncLog.setErrorMessage(errMsg);
            syncLog.setCompletedAt(failedAt);
            syncLogRepository.save(syncLog);

            updateAccountSyncState(account, rateRef.get(), "FAILED", errMsg, failedAt);
            notificationService.createNotification(
                    user, repo, "SYNC_FAILED", "ERROR",
                    "Repository sync failed: " + repo.getFullName(),
                    errMsg, "#/repositories/" + repo.getId());
            if (ex instanceof ApiException apiEx) {
                throw apiEx;
            }
            throw new GithubIntegrationException(HttpStatus.BAD_GATEWAY, "REPO_SYNC_FAILED", errMsg, ex);
        }
    }

    @Transactional
    public RepositoryEntity addAndSyncRepository(Long userId, String fullName) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        if (user.isDemo()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DEMO_MODE_READ_ONLY",
                    "Adding live GitHub repositories is unavailable in Development Demo Mode.");
        }
        GithubAccount account = githubAccountRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.PRECONDITION_REQUIRED, "GITHUB_NOT_CONNECTED",
                        "Connect your GitHub account before adding repositories."));

        String token = tokenEncryptionService.decrypt(account.getAccessTokenEncrypted());
        AtomicReference<RateLimitSnapshot> rateRef = new AtomicReference<>();
        GithubRepository ghRepo = githubApiClient.fetchRepository(token, fullName.trim(), rateRef);
        RepositoryEntity repo = upsertRepository(user, ghRepo, false);
        syncRepositoryContents(user, repo, token, rateRef);
        recalculateContributorTotals(userId);
        updateAccountSyncState(account, rateRef.get(), "COMPLETED", "Added and synchronized " + repo.getFullName(), Instant.now());
        notificationService.createNotification(
                user, repo, "NEW_ACTIVITY", "INFO",
                "Repository added: " + repo.getFullName(),
                "Successfully connected and synchronized " + repo.getFullName(),
                "#/repositories/" + repo.getId());
        return repo;
    }

    private RepositoryEntity upsertRepository(User user, GithubRepository ghRepo, boolean starred) {
        RepositoryEntity entity = repositoryJpaRepository.findByUserIdAndGithubRepoId(user.getId(), ghRepo.id())
                .orElseGet(RepositoryEntity::new);
        entity.setUser(user);
        entity.setGithubRepoId(ghRepo.id());
        entity.setName(ghRepo.name());
        entity.setFullName(ghRepo.fullName());
        entity.setOwnerLogin(ghRepo.owner() != null ? ghRepo.owner().login() : ghRepo.fullName().split("/")[0]);
        entity.setOwnerAvatarUrl(ghRepo.owner() != null ? ghRepo.owner().avatarUrl() : null);
        entity.setDescription(ghRepo.description());
        entity.setHtmlUrl(ghRepo.htmlUrl());
        entity.setDefaultBranch(ghRepo.defaultBranch() != null ? ghRepo.defaultBranch() : "main");
        entity.setLanguage(ghRepo.language());
        entity.setStarsCount(ghRepo.stargazersCount());
        entity.setForksCount(ghRepo.forksCount());
        entity.setWatchersCount(ghRepo.watchersCount());
        entity.setOpenIssuesCount(ghRepo.openIssuesCount());
        entity.setPrivate(ghRepo.isPrivate());
        entity.setStarred(starred || entity.isStarred());
        entity.setArchived(ghRepo.archived());
        entity.setFork(ghRepo.fork());
        entity.setPushedAt(ghRepo.pushedAt());
        entity.setGithubCreatedAt(ghRepo.createdAt());
        entity.setGithubUpdatedAt(ghRepo.updatedAt());
        return repositoryJpaRepository.save(entity);
    }

    private RepoSyncCounts syncRepositoryContents(
            User user,
            RepositoryEntity repo,
            String token,
            AtomicReference<RateLimitSnapshot> rateRef) {

        Map<String, Contributor> contributorCache = new HashMap<>();

        // 1. Contributors
        List<GithubContributor> ghContribs = githubApiClient.fetchContributors(token, repo.getFullName(), rateRef);
        for (GithubContributor ghC : ghContribs) {
            if (ghC.login() == null || ghC.login().isBlank()) {
                continue;
            }
            Contributor c = upsertContributor(user, ghC.id(), ghC.login(), null, null, ghC.avatarUrl(), ghC.htmlUrl(), contributorCache);
            RepositoryContributor rc = repositoryContributorRepository.findByRepositoryIdAndContributorId(repo.getId(), c.getId())
                    .orElseGet(() -> {
                        RepositoryContributor created = new RepositoryContributor();
                        created.setRepository(repo);
                        created.setContributor(c);
                        return created;
                    });
            rc.setCommitsCount(Math.max(rc.getCommitsCount(), ghC.contributions()));
            repositoryContributorRepository.save(rc);
        }

        // 2. Commits
        int commitCount = 0;
        List<GithubCommitItem> ghCommits = githubApiClient.fetchCommits(token, repo.getFullName(), repo.getDefaultBranch(), rateRef);
        for (GithubCommitItem item : ghCommits) {
            if (item.sha() == null) {
                continue;
            }
            CommitEntity commit = commitRepository.findByRepositoryIdAndSha(repo.getId(), item.sha())
                    .orElseGet(CommitEntity::new);
            commit.setRepository(repo);
            commit.setSha(item.sha());
            String msg = item.commit() != null && item.commit().message() != null ? item.commit().message() : "(no commit message)";
            commit.setMessage(msg);
            String authorName = item.commit() != null && item.commit().author() != null ? item.commit().author().name() : null;
            String authorEmail = item.commit() != null && item.commit().author() != null ? item.commit().author().email() : null;
            Instant committedAt = item.commit() != null && item.commit().author() != null && item.commit().author().date() != null
                    ? item.commit().author().date()
                    : Instant.now();
            String login = item.author() != null && item.author().login() != null ? item.author().login() : authorName;
            String avatar = item.author() != null ? item.author().avatarUrl() : null;
            String profile = item.author() != null ? item.author().htmlUrl() : null;
            Long ghUid = item.author() != null ? item.author().id() : null;

            Contributor contrib = null;
            if (login != null && !login.isBlank()) {
                final Contributor resolvedContrib = upsertContributor(user, ghUid, login, authorName, authorEmail, avatar, profile, contributorCache);
                contrib = resolvedContrib;
                RepositoryContributor rc = repositoryContributorRepository.findByRepositoryIdAndContributorId(repo.getId(), resolvedContrib.getId())
                        .orElseGet(() -> {
                            RepositoryContributor created = new RepositoryContributor();
                            created.setRepository(repo);
                            created.setContributor(resolvedContrib);
                            return created;
                        });
                if (rc.getLastContributionAt() == null || committedAt.isAfter(rc.getLastContributionAt())) {
                    rc.setLastContributionAt(committedAt);
                }
                repositoryContributorRepository.save(rc);
            }

            commit.setContributor(contrib);
            commit.setAuthorName(authorName);
            commit.setAuthorEmail(authorEmail);
            commit.setAuthorLogin(login);
            commit.setAuthorAvatarUrl(avatar);
            commit.setBranchName(repo.getDefaultBranch());
            commit.setHtmlUrl(item.htmlUrl());
            commit.setCommittedAt(committedAt);
            commitRepository.save(commit);
            commitCount++;
        }

        // 3. Issues (exclude pull requests returned by GitHub's /issues endpoint)
        int issueCount = 0;
        List<GithubIssue> ghIssues = githubApiClient.fetchIssues(token, repo.getFullName(), rateRef);
        for (GithubIssue ghI : ghIssues) {
            if (ghI.pullRequest() != null) {
                continue;
            }
            Issue issue = issueRepository.findByRepositoryIdAndIssueNumber(repo.getId(), ghI.number())
                    .orElseGet(Issue::new);
            issue.setRepository(repo);
            issue.setGithubIssueId(ghI.id());
            issue.setIssueNumber(ghI.number());
            issue.setTitle(ghI.title() != null ? ghI.title() : "Untitled issue");
            issue.setBody(ghI.body());
            issue.setState(ghI.state() != null ? ghI.state().toUpperCase() : "OPEN");
            String authorLogin = ghI.user() != null ? ghI.user().login() : null;
            issue.setAuthorLogin(authorLogin);
            issue.setAuthorAvatarUrl(ghI.user() != null ? ghI.user().avatarUrl() : null);
            if (authorLogin != null) {
                Contributor c = upsertContributor(user, ghI.user().id(), authorLogin, null, null,
                        ghI.user().avatarUrl(), ghI.user().htmlUrl(), contributorCache);
                issue.setContributor(c);
            }
            issue.setAssigneesJson(toAssigneesJson(ghI.assignees()));
            issue.setLabelsJson(toLabelsJson(ghI.labels()));
            issue.setCommentsCount(ghI.comments());
            issue.setHtmlUrl(ghI.htmlUrl());
            issue.setGithubCreatedAt(ghI.createdAt() != null ? ghI.createdAt() : Instant.now());
            issue.setGithubUpdatedAt(ghI.updatedAt() != null ? ghI.updatedAt() : Instant.now());
            issue.setClosedAt(ghI.closedAt());
            issueRepository.save(issue);
            issueCount++;
        }

        // 4. Pull Requests
        int prCount = 0;
        List<GithubPullRequest> ghPrs = githubApiClient.fetchPullRequests(token, repo.getFullName(), rateRef);
        int reviewChecks = 0;
        for (GithubPullRequest ghPr : ghPrs) {
            PullRequest pr = pullRequestRepository.findByRepositoryIdAndPrNumber(repo.getId(), ghPr.number())
                    .orElseGet(PullRequest::new);
            pr.setRepository(repo);
            pr.setGithubPrId(ghPr.id());
            pr.setPrNumber(ghPr.number());
            pr.setTitle(ghPr.title() != null ? ghPr.title() : "Untitled PR");
            pr.setBody(ghPr.body());
            boolean merged = ghPr.mergedAt() != null;
            pr.setMerged(merged);
            pr.setDraft(ghPr.draft());
            pr.setState(merged ? "MERGED" : (ghPr.state() != null ? ghPr.state().toUpperCase() : "OPEN"));

            String reviewStatus = merged ? "APPROVED" : "PENDING";
            if (!merged && "open".equalsIgnoreCase(ghPr.state()) && reviewChecks < 10) {
                List<GithubReview> reviews = githubApiClient.fetchPullRequestReviews(token, repo.getFullName(), ghPr.number(), rateRef);
                reviewStatus = deriveReviewStatus(reviews);
                reviewChecks++;
            }
            pr.setReviewStatus(reviewStatus);

            String authorLogin = ghPr.user() != null ? ghPr.user().login() : null;
            pr.setAuthorLogin(authorLogin);
            pr.setAuthorAvatarUrl(ghPr.user() != null ? ghPr.user().avatarUrl() : null);
            if (authorLogin != null) {
                Contributor c = upsertContributor(user, ghPr.user().id(), authorLogin, null, null,
                        ghPr.user().avatarUrl(), ghPr.user().htmlUrl(), contributorCache);
                pr.setContributor(c);
            }
            pr.setHeadBranch(ghPr.head() != null ? ghPr.head().ref() : null);
            pr.setBaseBranch(ghPr.base() != null ? ghPr.base().ref() : null);
            pr.setHtmlUrl(ghPr.htmlUrl());
            pr.setGithubCreatedAt(ghPr.createdAt() != null ? ghPr.createdAt() : Instant.now());
            pr.setGithubUpdatedAt(ghPr.updatedAt() != null ? ghPr.updatedAt() : Instant.now());
            pr.setMergedAt(ghPr.mergedAt());
            pr.setClosedAt(ghPr.closedAt());
            pullRequestRepository.save(pr);
            prCount++;
        }

        // 5. Releases
        int releaseCount = 0;
        Optional<GithubRelease> latestReleaseOpt = githubApiClient.fetchLatestRelease(token, repo.getFullName(), rateRef);
        Long latestId = latestReleaseOpt.map(GithubRelease::id).orElse(null);
        List<GithubRelease> ghReleases = githubApiClient.fetchReleases(token, repo.getFullName(), rateRef);
        for (GithubRelease ghRel : ghReleases) {
            boolean isNewRelease = releaseRepository.findByRepositoryIdAndGithubReleaseId(repo.getId(), ghRel.id()).isEmpty();
            ReleaseEntity rel = releaseRepository.findByRepositoryIdAndGithubReleaseId(repo.getId(), ghRel.id())
                    .orElseGet(ReleaseEntity::new);
            rel.setRepository(repo);
            rel.setGithubReleaseId(ghRel.id());
            rel.setName(ghRel.name() != null && !ghRel.name().isBlank() ? ghRel.name() : ghRel.tagName());
            rel.setTagName(ghRel.tagName());
            rel.setAuthorLogin(ghRel.author() != null ? ghRel.author().login() : null);
            rel.setAuthorAvatarUrl(ghRel.author() != null ? ghRel.author().avatarUrl() : null);
            rel.setBody(ghRel.body());
            rel.setDraft(ghRel.draft());
            rel.setPrerelease(ghRel.prerelease());
            rel.setLatest(latestId != null && latestId.equals(ghRel.id()));
            rel.setHtmlUrl(ghRel.htmlUrl());
            rel.setPublishedAt(ghRel.publishedAt());
            rel.setGithubCreatedAt(ghRel.createdAt());
            releaseRepository.save(rel);
            releaseCount++;

            if (isNewRelease && !ghRel.draft()) {
                notificationService.createNotification(
                        user, repo, "NEW_RELEASE", "INFO",
                        "New release " + ghRel.tagName() + " in " + repo.getFullName(),
                        rel.getName(), "#/repositories/" + repo.getId());
            }
        }

        // 6. Dependencies (GitHub SBOM -> Manifest files fallback -> Honest unavailable state)
        syncDependenciesForRepo(repo, token, rateRef);

        repo.setLastSyncedAt(Instant.now());
        repo.setSyncStatus("SYNCED");
        repositoryJpaRepository.save(repo);

        return new RepoSyncCounts(commitCount, issueCount, prCount, releaseCount);
    }

    private void syncDependenciesForRepo(
            RepositoryEntity repo,
            String token,
            AtomicReference<RateLimitSnapshot> rateRef) {
        List<DependencyEntity> extracted = new ArrayList<>();
        String status = "UNAVAILABLE";
        String message = "GitHub does not expose dependency graph data or supported manifest files for this repository.";

        try {
            Optional<SbomWrapper> sbom = githubApiClient.fetchSbom(token, repo.getFullName(), rateRef);
            if (sbom.isPresent()) {
                extracted.addAll(dependencyParserService.fromSbom(repo, sbom.get()));
                status = extracted.isEmpty() ? "AVAILABLE_EMPTY" : "AVAILABLE";
                message = extracted.isEmpty()
                        ? "GitHub Dependency Graph is enabled but reported zero dependencies."
                        : "Synchronized via GitHub Dependency Graph (SBOM).";
            }
        } catch (GithubIntegrationException ex) {
            if ("GITHUB_PERMISSION_DENIED".equals(ex.getCode())) {
                status = "PERMISSION_REQUIRED";
                message = "Dependency graph access denied or disabled in repository settings on GitHub.";
            }
            // Fall through to manifest file inspection
        }

        if (extracted.isEmpty()) {
            for (String manifest : MANIFEST_FILES) {
                try {
                    Optional<GithubContentFile> fileOpt = githubApiClient.fetchFileContent(token, repo.getFullName(), manifest, rateRef);
                    if (fileOpt.isPresent() && fileOpt.get().content() != null) {
                        List<DependencyEntity> parsed = dependencyParserService.parseManifest(repo, manifest, fileOpt.get().content());
                        extracted.addAll(parsed);
                    }
                } catch (GithubIntegrationException ex) {
                    log.debug("Manifest {} check skipped for {}: {}", manifest, repo.getFullName(), ex.getMessage());
                }
            }
            if (!extracted.isEmpty()) {
                status = "AVAILABLE";
                message = "Extracted from repository manifest files.";
            }
        }

        if (!extracted.isEmpty()) {
            Optional<List<DependabotAlert>> alertsOpt = githubApiClient.fetchDependabotAlerts(token, repo.getFullName(), rateRef);
            dependencyParserService.applyDependabotAlerts(extracted, alertsOpt.orElse(null), alertsOpt.isPresent());
            dependencyRepository.deleteByRepositoryId(repo.getId());
            dependencyRepository.flush();
            dependencyRepository.saveAll(extracted);
        }

        repo.setDependenciesStatus(status);
        repo.setDependenciesMessage(message);
    }

    private Contributor upsertContributor(
            User user,
            Long githubUserId,
            String username,
            String fullName,
            String email,
            String avatarUrl,
            String profileUrl,
            Map<String, Contributor> cache) {
        String key = username.toLowerCase();
        Contributor existing = cache.get(key);
        if (existing == null) {
            existing = contributorRepository.findByUserIdAndUsernameIgnoreCase(user.getId(), username)
                    .orElseGet(() -> {
                        Contributor c = new Contributor();
                        c.setUser(user);
                        c.setUsername(username);
                        return c;
                    });
        }
        if (githubUserId != null) {
            existing.setGithubUserId(githubUserId);
        }
        if (fullName != null && !fullName.isBlank() && (existing.getFullName() == null || existing.getFullName().isBlank())) {
            existing.setFullName(fullName);
        }
        if (email != null && !email.isBlank() && (existing.getEmail() == null || existing.getEmail().isBlank())) {
            existing.setEmail(email);
        }
        if (avatarUrl != null && !avatarUrl.isBlank()) {
            existing.setAvatarUrl(avatarUrl);
        }
        if (profileUrl != null && !profileUrl.isBlank()) {
            existing.setProfileUrl(profileUrl);
        }
        Contributor saved = contributorRepository.save(existing);
        cache.put(key, saved);
        return saved;
    }

    private void recalculateContributorTotals(Long userId) {
        List<Contributor> contributors = contributorRepository.findByUserId(userId);
        for (Contributor c : contributors) {
            List<RepositoryContributor> memberships = repositoryContributorRepository.findByContributorIdOrderByCommitsDesc(c.getId());
            int commits = 0;
            Instant latest = c.getLastContributionAt();
            for (RepositoryContributor rc : memberships) {
                commits += rc.getCommitsCount();
                if (rc.getLastContributionAt() != null && (latest == null || rc.getLastContributionAt().isAfter(latest))) {
                    latest = rc.getLastContributionAt();
                }
            }
            // Also count PRs and Issues directly for accuracy
            long prs = pullRequestRepository.count((root, q, cb) -> cb.equal(root.get("contributor").get("id"), c.getId()));
            long issues = issueRepository.count((root, q, cb) -> cb.equal(root.get("contributor").get("id"), c.getId()));
            long storedCommits = commitRepository.count((root, q, cb) -> cb.equal(root.get("contributor").get("id"), c.getId()));

            c.setTotalCommits((int) Math.max(commits, storedCommits));
            c.setTotalPullRequests((int) prs);
            c.setTotalIssuesCreated((int) issues);
            c.setLastContributionAt(latest);
            contributorRepository.save(c);
        }
    }

    private String deriveReviewStatus(List<GithubReview> reviews) {
        if (reviews == null || reviews.isEmpty()) {
            return "REVIEW_REQUIRED";
        }
        String latestState = "PENDING";
        for (GithubReview review : reviews) {
            if ("APPROVED".equalsIgnoreCase(review.state())
                    || "CHANGES_REQUESTED".equalsIgnoreCase(review.state())) {
                latestState = review.state().toUpperCase();
            }
        }
        return latestState;
    }

    private String toAssigneesJson(List<GithubUser> assignees) {
        if (assignees == null || assignees.isEmpty()) {
            return "[]";
        }
        List<String> logins = assignees.stream().map(GithubUser::login).toList();
        try {
            return objectMapper.writeValueAsString(logins);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }

    private String toLabelsJson(List<GithubIssue.GithubLabel> labels) {
        if (labels == null || labels.isEmpty()) {
            return "[]";
        }
        try {
            return objectMapper.writeValueAsString(labels);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }

    private void updateAccountSyncState(
            GithubAccount account,
            RateLimitSnapshot rate,
            String status,
            String message,
            Instant syncTime) {
        account.setLastSyncAt(syncTime);
        account.setLastSyncStatus(status);
        account.setLastSyncMessage(message != null && message.length() > 490 ? message.substring(0, 490) : message);
        if (rate != null) {
            account.setRateLimitRemaining(rate.remaining());
            account.setRateLimitResetAt(rate.resetAt());
        }
        githubAccountRepository.save(account);
    }

    private SyncResultDto toSyncResultDto(SynchronizationLog logEntity, String message) {
        return new SyncResultDto(
                logEntity.getId(),
                logEntity.getStatus(),
                logEntity.getSyncType(),
                logEntity.getReposSynced(),
                logEntity.getCommitsSynced(),
                logEntity.getIssuesSynced(),
                logEntity.getPrsSynced(),
                logEntity.getReleasesSynced(),
                message,
                logEntity.getStartedAt(),
                logEntity.getCompletedAt()
        );
    }

    private record RepoSyncCounts(int commits, int issues, int prs, int releases) {}
}

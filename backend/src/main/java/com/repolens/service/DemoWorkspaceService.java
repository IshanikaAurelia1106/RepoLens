package com.repolens.service;

import com.repolens.config.AppProperties;
import com.repolens.entity.*;
import com.repolens.exception.ApiException;
import com.repolens.repository.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provides an isolated, clearly labeled development-only demo workspace when APP_DEMO_MODE=true.
 * Demo records belong strictly to the dedicated demo user (is_demo = true) and never mix with real GitHub data.
 */
@Service
public class DemoWorkspaceService {

    private static final String DEMO_USERNAME = "repolens-demo";

    private final AppProperties appProperties;
    private final UserRepository userRepository;
    private final RepositoryJpaRepository repositoryJpaRepository;
    private final ContributorRepository contributorRepository;
    private final RepositoryContributorRepository repositoryContributorRepository;
    private final CommitRepository commitRepository;
    private final IssueRepository issueRepository;
    private final PullRequestRepository pullRequestRepository;
    private final ReleaseRepository releaseRepository;
    private final DependencyRepository dependencyRepository;
    private final SynchronizationLogRepository syncLogRepository;
    private final NotificationRepository notificationRepository;

    public DemoWorkspaceService(
            AppProperties appProperties,
            UserRepository userRepository,
            RepositoryJpaRepository repositoryJpaRepository,
            ContributorRepository contributorRepository,
            RepositoryContributorRepository repositoryContributorRepository,
            CommitRepository commitRepository,
            IssueRepository issueRepository,
            PullRequestRepository pullRequestRepository,
            ReleaseRepository releaseRepository,
            DependencyRepository dependencyRepository,
            SynchronizationLogRepository syncLogRepository,
            NotificationRepository notificationRepository) {
        this.appProperties = appProperties;
        this.userRepository = userRepository;
        this.repositoryJpaRepository = repositoryJpaRepository;
        this.contributorRepository = contributorRepository;
        this.repositoryContributorRepository = repositoryContributorRepository;
        this.commitRepository = commitRepository;
        this.issueRepository = issueRepository;
        this.pullRequestRepository = pullRequestRepository;
        this.releaseRepository = releaseRepository;
        this.dependencyRepository = dependencyRepository;
        this.syncLogRepository = syncLogRepository;
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public User getOrInitializeDemoUser() {
        if (!appProperties.isDemoMode()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "DEMO_MODE_DISABLED",
                    "Development Demo Mode is disabled. Configure GitHub OAuth credentials or set APP_DEMO_MODE=true for local evaluation.");
        }

        User demoUser = userRepository.findByUsername(DEMO_USERNAME).orElseGet(() -> {
            User u = new User();
            u.setUsername(DEMO_USERNAME);
            u.setDisplayName("Demo Engineering Workspace");
            u.setEmail("demo@repolens.local");
            u.setAvatarUrl("https://avatars.githubusercontent.com/u/9919?v=4");
            u.setDemo(true);
            u.setAutoSyncEnabled(false);
            return userRepository.save(u);
        });

        if (repositoryJpaRepository.countByUserId(demoUser.getId()) == 0) {
            seedDemoWorkspace(demoUser);
        }
        return demoUser;
    }

    private void seedDemoWorkspace(User user) {
        Instant now = Instant.now();

        RepositoryEntity coreApi = createRepo(user, 90001L, "repolens-core-api", "acme-eng/repolens-core-api",
                "acme-eng", "Core REST telemetry ingestion and analytics service", "Java",
                148, 24, 18, 4, true, false, now.minus(1, ChronoUnit.HOURS));
        RepositoryEntity webUi = createRepo(user, 90002L, "repolens-console", "acme-eng/repolens-console",
                "acme-eng", "Developer observability web dashboard and Chart.js reporting suite", "JavaScript",
                94, 15, 11, 3, true, false, now.minus(3, ChronoUnit.HOURS));
        RepositoryEntity cli = createRepo(user, 90003L, "repo-audit-cli", "acme-eng/repo-audit-cli",
                "acme-eng", "Command-line SBOM and release verification tool", "Go",
                62, 9, 8, 2, false, false, now.minus(2, ChronoUnit.DAYS));
        RepositoryEntity mlWorker = createRepo(user, 90004L, "pr-triage-worker", "acme-eng/pr-triage-worker",
                "acme-eng", "Automated labeling and complexity scoring worker for pull requests", "Python",
                41, 6, 7, 1, false, false, now.minus(5, ChronoUnit.DAYS));
        RepositoryEntity legacy = createRepo(user, 90005L, "legacy-webhook-relay", "acme-eng/legacy-webhook-relay",
                "acme-eng", "Deprecated webhook forwarder replaced by core-api", "TypeScript",
                19, 3, 2, 0, false, true, now.minus(40, ChronoUnit.DAYS));

        Contributor alice = createContributor(user, 1001L, "alice-chen", "Alice Chen", "alice@acme.dev",
                "https://avatars.githubusercontent.com/u/101?v=4", 42, 7, 3, now.minus(1, ChronoUnit.HOURS));
        Contributor marcus = createContributor(user, 1002L, "marcus-wright", "Marcus Wright", "marcus@acme.dev",
                "https://avatars.githubusercontent.com/u/102?v=4", 31, 5, 4, now.minus(3, ChronoUnit.HOURS));
        Contributor priya = createContributor(user, 1003L, "priya-nair", "Priya Nair", "priya@acme.dev",
                "https://avatars.githubusercontent.com/u/103?v=4", 24, 4, 2, now.minus(1, ChronoUnit.DAYS));
        Contributor david = createContributor(user, 1004L, "david-kim", "David Kim", "david@acme.dev",
                "https://avatars.githubusercontent.com/u/104?v=4", 16, 2, 2, now.minus(3, ChronoUnit.DAYS));

        linkRepoContributor(coreApi, alice, 24, 4, 2, now.minus(1, ChronoUnit.HOURS));
        linkRepoContributor(coreApi, marcus, 14, 2, 1, now.minus(6, ChronoUnit.HOURS));
        linkRepoContributor(webUi, marcus, 17, 3, 2, now.minus(3, ChronoUnit.HOURS));
        linkRepoContributor(webUi, priya, 15, 2, 1, now.minus(1, ChronoUnit.DAYS));
        linkRepoContributor(cli, alice, 18, 3, 1, now.minus(2, ChronoUnit.DAYS));
        linkRepoContributor(cli, david, 10, 1, 1, now.minus(3, ChronoUnit.DAYS));
        linkRepoContributor(mlWorker, priya, 9, 2, 1, now.minus(5, ChronoUnit.DAYS));
        linkRepoContributor(legacy, david, 6, 1, 1, now.minus(40, ChronoUnit.DAYS));

        // Seed commits across the past 30 days for meaningful charts
        List<RepositoryEntity> repos = List.of(coreApi, webUi, cli, mlWorker);
        List<Contributor> contribs = List.of(alice, marcus, priya, david);
        String[] messages = {
                "feat(sync): handle GitHub Link header pagination with rate-limit backoff",
                "fix(db): add composite index on commits(repository_id, committed_at)",
                "refactor(ui): simplify repository filter toolbar state management",
                "chore(deps): bump spring-boot-starter-parent to 3.3.5",
                "feat(analytics): compute PR merge rate and issue resolution duration",
                "fix(security): enforce HttpOnly SameSite cookie on OAuth callback",
                "docs(readme): document MySQL 8 Flyway migration verification steps",
                "test(sync): add Mockito integration tests for dependency SBOM parser"
        };
        for (int i = 0; i < 36; i++) {
            RepositoryEntity r = repos.get(i % repos.size());
            Contributor c = contribs.get(i % contribs.size());
            CommitEntity commit = new CommitEntity();
            commit.setRepository(r);
            commit.setContributor(c);
            commit.setSha(String.format("a%07d9e4f2c1b8a7d6e5f4c3b2a1908%04d", i + 100, i));
            commit.setMessage(messages[i % messages.length]);
            commit.setAuthorName(c.getFullName());
            commit.setAuthorEmail(c.getEmail());
            commit.setAuthorLogin(c.getUsername());
            commit.setAuthorAvatarUrl(c.getAvatarUrl());
            commit.setBranchName(r.getDefaultBranch());
            commit.setHtmlUrl(r.getHtmlUrl() + "/commit/" + commit.getSha());
            commit.setCommittedAt(now.minus((long) (i * 18L + 1), ChronoUnit.HOURS));
            commitRepository.save(commit);
        }

        // Issues
        createIssue(coreApi, alice, 101, "Add exponential backoff on GitHub 502 responses", "OPEN",
                "[\"alice-chen\"]", "[{\"name\":\"reliability\",\"color\":\"4d6b53\"}]", 4, now.minus(4, ChronoUnit.DAYS), null);
        createIssue(coreApi, marcus, 102, "Verify Flyway checksum validation in CI", "CLOSED",
                "[\"marcus-wright\"]", "[{\"name\":\"database\",\"color\":\"5a6570\"}]", 2, now.minus(12, ChronoUnit.DAYS), now.minus(9, ChronoUnit.DAYS));
        createIssue(webUi, priya, 44, "Support CSV export from analytics date filter", "OPEN",
                "[]", "[{\"name\":\"enhancement\",\"color\":\"5c735e\"}]", 1, now.minus(2, ChronoUnit.DAYS), null);
        createIssue(webUi, marcus, 45, "Fix chart resize flicker when collapsing sidebar", "CLOSED",
                "[\"priya-nair\"]", "[{\"name\":\"bug\",\"color\":\"b45348\"}]", 5, now.minus(8, ChronoUnit.DAYS), now.minus(6, ChronoUnit.DAYS));
        createIssue(cli, david, 19, "Detect Cargo.lock transitive workspace packages", "OPEN",
                "[\"david-kim\"]", "[{\"name\":\"dependencies\",\"color\":\"64748b\"}]", 3, now.minus(5, ChronoUnit.DAYS), null);

        // Pull Requests
        createPr(coreApi, alice, 210, "feat: encrypt GitHub OAuth tokens with AES-256-GCM", "MERGED", false, true, "APPROVED",
                "feat/token-aes-gcm", "main", now.minus(6, ChronoUnit.DAYS), now.minus(5, ChronoUnit.DAYS));
        createPr(coreApi, marcus, 214, "fix: prevent duplicate contributor rows on concurrent sync", "OPEN", false, false, "REVIEW_REQUIRED",
                "fix/contrib-upsert", "main", now.minus(1, ChronoUnit.DAYS), null);
        createPr(webUi, priya, 88, "feat: interactive language breakdown donut and commit trend charts", "MERGED", false, true, "APPROVED",
                "feat/analytics-charts", "main", now.minus(9, ChronoUnit.DAYS), now.minus(7, ChronoUnit.DAYS));
        createPr(cli, david, 31, "wip: support SPDX 2.3 JSON export flag", "OPEN", true, false, "PENDING",
                "wip/spdx-export", "main", now.minus(2, ChronoUnit.DAYS), null);
        createPr(mlWorker, priya, 12, "chore: remove deprecated Python 3.9 typing shim", "CLOSED", false, false, "CHANGES_REQUESTED",
                "chore/py312", "main", now.minus(14, ChronoUnit.DAYS), null);

        // Releases
        createRelease(coreApi, 801L, "RepoLens Core v1.4.0", "v1.4.0", alice,
                "Added scheduled synchronization polling, SBOM parsing, and Flyway MySQL 8 schema hardening.", false, true, now.minus(3, ChronoUnit.DAYS));
        createRelease(webUi, 802L, "Console v1.3.2", "v1.3.2", priya,
                "Improved responsive table layout and added repository detail tabs.", false, true, now.minus(6, ChronoUnit.DAYS));
        createRelease(cli, 803L, "Audit CLI v0.9.0-rc1", "v0.9.0-rc1", david,
                "Release candidate with Go module and Maven pom.xml manifest inspection.", true, true, now.minus(10, ChronoUnit.DAYS));

        // Dependencies (honest UNKNOWN vulnerability status unless real advisory exists)
        createDep(coreApi, "org.springframework.boot:spring-boot-starter-web", "3.3.5", "Maven", "pom.xml", "RUNTIME", "NONE_REPORTED", "No open Dependabot alerts reported");
        createDep(coreApi, "org.flywaydb:flyway-mysql", "10.17.0", "Maven", "pom.xml", "RUNTIME", "NONE_REPORTED", "No open Dependabot alerts reported");
        createDep(coreApi, "io.jsonwebtoken:jjwt-api", "0.12.6", "Maven", "pom.xml", "RUNTIME", "NONE_REPORTED", "No open Dependabot alerts reported");
        createDep(webUi, "chart.js", "^4.4.4", "npm", "package.json", "RUNTIME", "NONE_REPORTED", "No open Dependabot alerts reported");
        createDep(cli, "github.com/google/go-github/v62", "v62.0.0", "Go", "go.mod", "RUNTIME", "UNKNOWN", "Dependabot alerts unavailable in demo workspace");
        createDep(mlWorker, "httpx", ">=0.27.0", "PyPI", "requirements.txt", "RUNTIME", "UNKNOWN", "Dependabot alerts unavailable in demo workspace");

        // Sync log
        SynchronizationLog logEntry = new SynchronizationLog();
        logEntry.setUser(user);
        logEntry.setSyncType("DEMO_SEED");
        logEntry.setStatus("COMPLETED");
        logEntry.setReposSynced(5);
        logEntry.setCommitsSynced(36);
        logEntry.setIssuesSynced(5);
        logEntry.setPrsSynced(5);
        logEntry.setReleasesSynced(3);
        logEntry.setStartedAt(now.minus(15, ChronoUnit.MINUTES));
        logEntry.setCompletedAt(now.minus(14, ChronoUnit.MINUTES));
        syncLogRepository.save(logEntry);

        // Notifications
        Notification n1 = new Notification();
        n1.setUser(user);
        n1.setRepository(coreApi);
        n1.setType("NEW_RELEASE");
        n1.setSeverity("INFO");
        n1.setTitle("Development Demo Workspace Active");
        n1.setMessage("You are viewing isolated sample data. Connect a real GitHub account in Settings to sync live repositories.");
        n1.setLinkUrl("#/settings");
        notificationRepository.save(n1);
    }

    private RepositoryEntity createRepo(
            User user, Long ghId, String name, String fullName, String owner, String desc,
            String lang, int stars, int forks, int watchers, int openIssues,
            boolean starred, boolean archived, Instant pushedAt) {
        RepositoryEntity r = new RepositoryEntity();
        r.setUser(user);
        r.setGithubRepoId(ghId);
        r.setName(name);
        r.setFullName(fullName);
        r.setOwnerLogin(owner);
        r.setOwnerAvatarUrl("https://avatars.githubusercontent.com/u/9919?v=4");
        r.setDescription(desc);
        r.setHtmlUrl("https://github.com/" + fullName);
        r.setDefaultBranch("main");
        r.setLanguage(lang);
        r.setStarsCount(stars);
        r.setForksCount(forks);
        r.setWatchersCount(watchers);
        r.setOpenIssuesCount(openIssues);
        r.setStarred(starred);
        r.setArchived(archived);
        r.setPushedAt(pushedAt);
        r.setGithubCreatedAt(pushedAt.minus(90, ChronoUnit.DAYS));
        r.setGithubUpdatedAt(pushedAt);
        r.setLastSyncedAt(Instant.now());
        r.setSyncStatus("SYNCED");
        r.setDependenciesStatus("TypeScript".equals(lang) ? "UNAVAILABLE" : "AVAILABLE");
        r.setDependenciesMessage("TypeScript".equals(lang)
                ? "Archived repository does not expose active dependency graph."
                : "Extracted from manifest files in demo workspace.");
        return repositoryJpaRepository.save(r);
    }

    private Contributor createContributor(
            User user, Long ghId, String username, String fullName, String email,
            String avatar, int commits, int prs, int issues, Instant lastAt) {
        Contributor c = new Contributor();
        c.setUser(user);
        c.setGithubUserId(ghId);
        c.setUsername(username);
        c.setFullName(fullName);
        c.setEmail(email);
        c.setAvatarUrl(avatar);
        c.setProfileUrl("https://github.com/" + username);
        c.setTotalCommits(commits);
        c.setTotalPullRequests(prs);
        c.setTotalIssuesCreated(issues);
        c.setLastContributionAt(lastAt);
        return contributorRepository.save(c);
    }

    private void linkRepoContributor(RepositoryEntity r, Contributor c, int commits, int prs, int issues, Instant lastAt) {
        RepositoryContributor rc = new RepositoryContributor();
        rc.setRepository(r);
        rc.setContributor(c);
        rc.setCommitsCount(commits);
        rc.setPullRequestsCount(prs);
        rc.setIssuesCount(issues);
        rc.setLastContributionAt(lastAt);
        repositoryContributorRepository.save(rc);
    }

    private void createIssue(
            RepositoryEntity r, Contributor author, int num, String title, String state,
            String assigneesJson, String labelsJson, int comments, Instant createdAt, Instant closedAt) {
        Issue i = new Issue();
        i.setRepository(r);
        i.setContributor(author);
        i.setGithubIssueId(r.getGithubRepoId() * 100 + num);
        i.setIssueNumber(num);
        i.setTitle(title);
        i.setState(state);
        i.setAuthorLogin(author.getUsername());
        i.setAuthorAvatarUrl(author.getAvatarUrl());
        i.setAssigneesJson(assigneesJson);
        i.setLabelsJson(labelsJson);
        i.setCommentsCount(comments);
        i.setHtmlUrl(r.getHtmlUrl() + "/issues/" + num);
        i.setGithubCreatedAt(createdAt);
        i.setGithubUpdatedAt(closedAt != null ? closedAt : createdAt.plus(1, ChronoUnit.DAYS));
        i.setClosedAt(closedAt);
        issueRepository.save(i);
    }

    private void createPr(
            RepositoryEntity r, Contributor author, int num, String title, String state,
            boolean draft, boolean merged, String reviewStatus, String head, String base,
            Instant createdAt, Instant mergedAt) {
        PullRequest pr = new PullRequest();
        pr.setRepository(r);
        pr.setContributor(author);
        pr.setGithubPrId(r.getGithubRepoId() * 1000 + num);
        pr.setPrNumber(num);
        pr.setTitle(title);
        pr.setState(state);
        pr.setDraft(draft);
        pr.setMerged(merged);
        pr.setReviewStatus(reviewStatus);
        pr.setAuthorLogin(author.getUsername());
        pr.setAuthorAvatarUrl(author.getAvatarUrl());
        pr.setHeadBranch(head);
        pr.setBaseBranch(base);
        pr.setHtmlUrl(r.getHtmlUrl() + "/pull/" + num);
        pr.setGithubCreatedAt(createdAt);
        pr.setGithubUpdatedAt(mergedAt != null ? mergedAt : createdAt.plus(4, ChronoUnit.HOURS));
        pr.setMergedAt(mergedAt);
        pr.setClosedAt("CLOSED".equals(state) ? createdAt.plus(1, ChronoUnit.DAYS) : mergedAt);
        pullRequestRepository.save(pr);
    }

    private void createRelease(
            RepositoryEntity r, Long ghId, String name, String tag, Contributor author,
            String body, boolean prerelease, boolean latest, Instant pubAt) {
        ReleaseEntity rel = new ReleaseEntity();
        rel.setRepository(r);
        rel.setGithubReleaseId(ghId);
        rel.setName(name);
        rel.setTagName(tag);
        rel.setAuthorLogin(author.getUsername());
        rel.setAuthorAvatarUrl(author.getAvatarUrl());
        rel.setBody(body);
        rel.setPrerelease(prerelease);
        rel.setLatest(latest);
        rel.setHtmlUrl(r.getHtmlUrl() + "/releases/tag/" + tag);
        rel.setPublishedAt(pubAt);
        rel.setGithubCreatedAt(pubAt);
        releaseRepository.save(rel);
    }

    private void createDep(
            RepositoryEntity r, String pkg, String ver, String eco, String manifest,
            String type, String vulnStatus, String vulnSummary) {
        DependencyEntity d = new DependencyEntity();
        d.setRepository(r);
        d.setPackageName(pkg);
        d.setVersionSpec(ver);
        d.setEcosystem(eco);
        d.setManifestPath(manifest);
        d.setDependencyType(type);
        d.setVulnerabilityStatus(vulnStatus);
        d.setVulnerabilitySummary(vulnSummary);
        dependencyRepository.save(d);
    }
}

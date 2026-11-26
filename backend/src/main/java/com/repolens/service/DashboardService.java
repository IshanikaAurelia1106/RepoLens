package com.repolens.service;

import com.repolens.dto.DashboardActivityDto;
import com.repolens.dto.DashboardActivityDto.ActivityPoint;
import com.repolens.dto.DashboardActivityDto.CommunityActivityItem;
import com.repolens.dto.DashboardActivityDto.LatestContribution;
import com.repolens.dto.DashboardSummaryDto;
import com.repolens.dto.DashboardSummaryDto.DatabaseStatusDto;
import com.repolens.dto.TopContributorDto;
import com.repolens.dto.TopRepositoryDto;
import com.repolens.entity.*;
import com.repolens.repository.*;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;
import javax.sql.DataSource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

    private final RepositoryJpaRepository repositoryJpaRepository;
    private final ContributorRepository contributorRepository;
    private final IssueRepository issueRepository;
    private final PullRequestRepository pullRequestRepository;
    private final CommitRepository commitRepository;
    private final ReleaseRepository releaseRepository;
    private final DependencyRepository dependencyRepository;
    private final GithubAccountRepository githubAccountRepository;
    private final SynchronizationLogRepository syncLogRepository;
    private final DataSource dataSource;

    public DashboardService(
            RepositoryJpaRepository repositoryJpaRepository,
            ContributorRepository contributorRepository,
            IssueRepository issueRepository,
            PullRequestRepository pullRequestRepository,
            CommitRepository commitRepository,
            ReleaseRepository releaseRepository,
            DependencyRepository dependencyRepository,
            GithubAccountRepository githubAccountRepository,
            SynchronizationLogRepository syncLogRepository,
            DataSource dataSource) {
        this.repositoryJpaRepository = repositoryJpaRepository;
        this.contributorRepository = contributorRepository;
        this.issueRepository = issueRepository;
        this.pullRequestRepository = pullRequestRepository;
        this.commitRepository = commitRepository;
        this.releaseRepository = releaseRepository;
        this.dependencyRepository = dependencyRepository;
        this.githubAccountRepository = githubAccountRepository;
        this.syncLogRepository = syncLogRepository;
        this.dataSource = dataSource;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryDto getSummary(Long userId) {
        long totalRepos = repositoryJpaRepository.countByUserId(userId);
        long totalContributors = contributorRepository.countByUserId(userId);
        long totalIssues = issueRepository.countByRepositoryUserId(userId);
        long openIssues = issueRepository.countByRepositoryUserIdAndStateIgnoreCase(userId, "OPEN");
        long closedIssues = issueRepository.countByRepositoryUserIdAndStateIgnoreCase(userId, "CLOSED");
        long totalPrs = pullRequestRepository.countByRepositoryUserId(userId);
        long mergedPrs = pullRequestRepository.countByRepositoryUserIdAndMergedTrue(userId);
        long unmergedPrs = Math.max(0, totalPrs - mergedPrs);
        long totalCommits = commitRepository.countByRepositoryUserId(userId);
        long totalReleases = releaseRepository.countByRepositoryUserId(userId);
        long totalDependencies = dependencyRepository.countByRepositoryUserId(userId);

        Map<String, Long> langDist = new LinkedHashMap<>();
        for (Object[] row : repositoryJpaRepository.countByLanguageForUser(userId)) {
            langDist.put(String.valueOf(row[0]), ((Number) row[1]).longValue());
        }

        DatabaseStatusDto dbStatus = resolveDatabaseStatus(userId);

        return new DashboardSummaryDto(
                totalRepos,
                totalContributors,
                totalIssues,
                openIssues,
                closedIssues,
                totalPrs,
                mergedPrs,
                unmergedPrs,
                totalCommits,
                totalReleases,
                totalDependencies,
                langDist,
                dbStatus
        );
    }

    @Transactional(readOnly = true)
    public DashboardActivityDto getActivity(Long userId, int days) {
        int clampedDays = Math.min(90, Math.max(7, days));
        LocalDate end = LocalDate.now(ZoneOffset.UTC);
        LocalDate start = end.minusDays(clampedDays - 1L);
        Instant since = start.atStartOfDay(ZoneOffset.UTC).toInstant();

        Map<String, long[]> buckets = new LinkedHashMap<>();
        for (int i = 0; i < clampedDays; i++) {
            String key = start.plusDays(i).toString();
            buckets.put(key, new long[3]); // [0]=commits, [1]=prs, [2]=issues
        }

        for (CommitEntity c : commitRepository.findByUserIdSince(userId, since)) {
            String day = c.getCommittedAt().atZone(ZoneOffset.UTC).toLocalDate().toString();
            long[] arr = buckets.get(day);
            if (arr != null) {
                arr[0]++;
            }
        }
        for (PullRequest pr : pullRequestRepository.findByUserIdSince(userId, since)) {
            String day = pr.getGithubCreatedAt().atZone(ZoneOffset.UTC).toLocalDate().toString();
            long[] arr = buckets.get(day);
            if (arr != null) {
                arr[1]++;
            }
        }
        for (Issue issue : issueRepository.findByUserIdSince(userId, since)) {
            String day = issue.getGithubCreatedAt().atZone(ZoneOffset.UTC).toLocalDate().toString();
            long[] arr = buckets.get(day);
            if (arr != null) {
                arr[2]++;
            }
        }

        List<ActivityPoint> timeline = buckets.entrySet().stream()
                .map(e -> new ActivityPoint(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2]))
                .toList();

        // Latest contributions from recent commits
        List<CommitEntity> recentCommits = commitRepository.findRecentByUserId(userId, PageRequest.of(0, 8)).getContent();
        List<LatestContribution> latestContributions = recentCommits.stream()
                .map(c -> {
                    Contributor contrib = c.getContributor();
                    String firstLine = c.getMessage().split("\\R", 2)[0];
                    if (firstLine.length() > 72) {
                        firstLine = firstLine.substring(0, 69) + "...";
                    }
                    return new LatestContribution(
                            contrib != null ? contrib.getId() : null,
                            contrib != null ? contrib.getUsername() : (c.getAuthorLogin() != null ? c.getAuthorLogin() : c.getAuthorName()),
                            contrib != null ? contrib.getFullName() : c.getAuthorName(),
                            contrib != null ? contrib.getAvatarUrl() : c.getAuthorAvatarUrl(),
                            "Committed: " + firstLine,
                            c.getRepository().getFullName(),
                            c.getRepository().getId(),
                            c.getCommittedAt()
                    );
                })
                .toList();

        // Recent community activity combining issues, PRs, releases
        List<CommunityActivityItem> community = new ArrayList<>();
        for (PullRequest pr : pullRequestRepository.findRecentByUserId(userId, PageRequest.of(0, 6)).getContent()) {
            String label = pr.isMerged() ? "Merged PR #" + pr.getPrNumber() : "PR #" + pr.getPrNumber() + " (" + pr.getState() + ")";
            community.add(new CommunityActivityItem(
                    "PULL_REQUEST",
                    label + ": " + pr.getTitle(),
                    pr.getRepository().getFullName(),
                    pr.getRepository().getId(),
                    pr.getAuthorLogin(),
                    pr.getAuthorAvatarUrl(),
                    pr.getHtmlUrl(),
                    pr.getGithubUpdatedAt()
            ));
        }
        for (Issue issue : issueRepository.findRecentByUserId(userId, PageRequest.of(0, 6)).getContent()) {
            community.add(new CommunityActivityItem(
                    "ISSUE",
                    "Issue #" + issue.getIssueNumber() + " (" + issue.getState() + "): " + issue.getTitle(),
                    issue.getRepository().getFullName(),
                    issue.getRepository().getId(),
                    issue.getAuthorLogin(),
                    issue.getAuthorAvatarUrl(),
                    issue.getHtmlUrl(),
                    issue.getGithubUpdatedAt()
            ));
        }
        for (ReleaseEntity rel : releaseRepository.findRecentByUserId(userId, PageRequest.of(0, 4)).getContent()) {
            community.add(new CommunityActivityItem(
                    "RELEASE",
                    "Release " + rel.getTagName() + ": " + (rel.getName() != null ? rel.getName() : rel.getTagName()),
                    rel.getRepository().getFullName(),
                    rel.getRepository().getId(),
                    rel.getAuthorLogin(),
                    rel.getAuthorAvatarUrl(),
                    rel.getHtmlUrl(),
                    rel.getPublishedAt() != null ? rel.getPublishedAt() : rel.getCreatedAt()
            ));
        }
        community.sort(Comparator.comparing(CommunityActivityItem::timestamp, Comparator.nullsLast(Comparator.reverseOrder())));
        if (community.size() > 10) {
            community = community.subList(0, 10);
        }

        return new DashboardActivityDto(timeline, latestContributions, community);
    }

    @Transactional(readOnly = true)
    public List<TopRepositoryDto> getTopRepositories(Long userId) {
        Instant since30d = Instant.now().minus(30, ChronoUnit.DAYS);
        Map<Long, Long> recentMap = new HashMap<>();
        for (Object[] row : commitRepository.countRecentCommitsByRepository(userId, since30d)) {
            recentMap.put(((Number) row[0]).longValue(), ((Number) row[4]).longValue());
        }
        Map<Long, Long> totalMap = new HashMap<>();
        for (Object[] row : commitRepository.countTotalCommitsByRepository(userId)) {
            totalMap.put(((Number) row[0]).longValue(), ((Number) row[4]).longValue());
        }

        List<RepositoryEntity> repos = repositoryJpaRepository.findByUserId(userId);
        List<TopRepositoryDto> ranked = repos.stream()
                .map(r -> {
                    long recent = recentMap.getOrDefault(r.getId(), 0L);
                    long total = totalMap.getOrDefault(r.getId(), 0L);
                    return new TopRepositoryDto(
                            r.getId(),
                            r.getName(),
                            r.getFullName(),
                            r.getLanguage(),
                            recent,
                            total,
                            r.getStarsCount(),
                            r.getOpenIssuesCount(),
                            0.0
                    );
                })
                .sorted(Comparator.comparingLong(TopRepositoryDto::recentCommits).reversed()
                        .thenComparingLong(TopRepositoryDto::totalCommits).reversed()
                        .thenComparingInt(TopRepositoryDto::starsCount).reversed())
                .limit(6)
                .toList();

        long maxCommits = ranked.stream()
                .mapToLong(r -> r.recentCommits() > 0 ? r.recentCommits() : r.totalCommits())
                .max()
                .orElse(1L);
        if (maxCommits <= 0) {
            maxCommits = 1L;
        }
        long denom = maxCommits;
        return ranked.stream()
                .map(r -> {
                    long numerator = r.recentCommits() > 0 ? r.recentCommits() : r.totalCommits();
                    double ratio = Math.min(1.0, (double) numerator / denom);
                    return new TopRepositoryDto(
                            r.id(), r.name(), r.fullName(), r.language(),
                            r.recentCommits(), r.totalCommits(), r.starsCount(), r.openIssuesCount(), ratio
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TopContributorDto> getTopContributors(Long userId) {
        return contributorRepository.findAll(
                        (root, q, cb) -> cb.equal(root.get("user").get("id"), userId),
                        PageRequest.of(0, 8, Sort.by(Sort.Direction.DESC, "totalCommits")))
                .getContent()
                .stream()
                .map(c -> new TopContributorDto(
                        c.getId(),
                        c.getUsername(),
                        c.getFullName(),
                        c.getAvatarUrl(),
                        c.getTotalCommits(),
                        c.getTotalPullRequests(),
                        c.getTotalIssuesCreated(),
                        c.getLastContributionAt()
                ))
                .toList();
    }

    private DatabaseStatusDto resolveDatabaseStatus(Long userId) {
        boolean connected = false;
        String engine = "Unknown";
        try (Connection conn = dataSource.getConnection()) {
            connected = conn.isValid(2);
            DatabaseMetaData meta = conn.getMetaData();
            engine = meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion();
        } catch (Exception ex) {
            connected = false;
        }

        Optional<GithubAccount> ghOpt = githubAccountRepository.findByUserId(userId);
        Optional<SynchronizationLog> lastSuccessLog = syncLogRepository
                .findTopByUserIdAndStatusOrderByCompletedAtDesc(userId, "COMPLETED");
        Optional<SynchronizationLog> latestLog = syncLogRepository.findTopByUserIdOrderByStartedAtDesc(userId);

        Instant lastSuccess = ghOpt.map(GithubAccount::getLastSyncAt)
                .or(() -> lastSuccessLog.map(SynchronizationLog::getCompletedAt))
                .orElse(null);
        String syncStatus = ghOpt.map(GithubAccount::getLastSyncStatus)
                .or(() -> latestLog.map(SynchronizationLog::getStatus))
                .orElse("NEVER");
        String syncMessage = ghOpt.map(GithubAccount::getLastSyncMessage)
                .or(() -> latestLog.map(SynchronizationLog::getErrorMessage))
                .orElse(null);

        return new DatabaseStatusDto(connected, engine, lastSuccess, syncStatus, syncMessage);
    }
}

package com.repolens.service;

import com.repolens.dto.AnalyticsOverviewDto;
import com.repolens.dto.AnalyticsOverviewDto.MostActiveProject;
import com.repolens.dto.AnalyticsOverviewDto.RepoComparisonItem;
import com.repolens.dto.AnalyticsOverviewDto.RepoGrowthPoint;
import com.repolens.dto.CommitAnalyticsDto;
import com.repolens.dto.CommitAnalyticsDto.DailyCommitCount;
import com.repolens.dto.CommitAnalyticsDto.MonthlyCommitCount;
import com.repolens.dto.CommitAnalyticsDto.WeekdayCommitCount;
import com.repolens.dto.ContributorAnalyticsDto;
import com.repolens.dto.ContributorAnalyticsDto.ContributorActivityItem;
import com.repolens.entity.*;
import com.repolens.repository.*;
import java.time.*;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {

    private final RepositoryJpaRepository repositoryJpaRepository;
    private final CommitRepository commitRepository;
    private final PullRequestRepository pullRequestRepository;
    private final IssueRepository issueRepository;
    private final ReleaseRepository releaseRepository;
    private final ContributorRepository contributorRepository;

    public AnalyticsService(
            RepositoryJpaRepository repositoryJpaRepository,
            CommitRepository commitRepository,
            PullRequestRepository pullRequestRepository,
            IssueRepository issueRepository,
            ReleaseRepository releaseRepository,
            ContributorRepository contributorRepository) {
        this.repositoryJpaRepository = repositoryJpaRepository;
        this.commitRepository = commitRepository;
        this.pullRequestRepository = pullRequestRepository;
        this.issueRepository = issueRepository;
        this.releaseRepository = releaseRepository;
        this.contributorRepository = contributorRepository;
    }

    @Transactional(readOnly = true)
    public AnalyticsOverviewDto getOverview(Long userId, String range, LocalDate startDate, LocalDate endDate) {
        DateWindow window = resolveWindow(range, startDate, endDate);

        List<CommitEntity> commits = filterCommits(commitRepository.findByUserIdSince(userId, window.startInstant()), window);
        List<PullRequest> prs = filterPrs(pullRequestRepository.findByUserIdSince(userId, window.startInstant()), window);
        List<Issue> issues = filterIssues(issueRepository.findByUserIdSince(userId, window.startInstant()), window);

        long totalPrs = prs.size();
        long mergedPrs = prs.stream().filter(PullRequest::isMerged).count();
        double mergeRate = totalPrs > 0 ? Math.round((mergedPrs * 1000.0) / totalPrs) / 10.0 : 0.0;

        List<Issue> closedIssues = issues.stream()
                .filter(i -> i.getClosedAt() != null && !i.getClosedAt().isBefore(i.getGithubCreatedAt()))
                .toList();
        Double avgResolutionHours = null;
        if (!closedIssues.isEmpty()) {
            double avgHours = closedIssues.stream()
                    .mapToLong(i -> Duration.between(i.getGithubCreatedAt(), i.getClosedAt()).toMinutes())
                    .average()
                    .orElse(0.0) / 60.0;
            avgResolutionHours = Math.round(avgHours * 10.0) / 10.0;
        }

        Map<String, Long> langDist = new LinkedHashMap<>();
        for (Object[] row : repositoryJpaRepository.countByLanguageForUser(userId)) {
            langDist.put(String.valueOf(row[0]), ((Number) row[1]).longValue());
        }

        List<RepositoryEntity> repos = repositoryJpaRepository.findByUserId(userId);
        List<RepoGrowthPoint> repoGrowth = computeRepositoryGrowth(repos);

        Map<Long, Long> commitsByRepo = new HashMap<>();
        for (CommitEntity c : commits) {
            commitsByRepo.merge(c.getRepository().getId(), 1L, Long::sum);
        }
        Map<Long, Long> prsByRepo = new HashMap<>();
        Map<Long, Long> mergedPrsByRepo = new HashMap<>();
        for (PullRequest pr : prs) {
            long rid = pr.getRepository().getId();
            prsByRepo.merge(rid, 1L, Long::sum);
            if (pr.isMerged()) {
                mergedPrsByRepo.merge(rid, 1L, Long::sum);
            }
        }
        Map<Long, Long> issuesByRepo = new HashMap<>();
        for (Issue i : issues) {
            issuesByRepo.merge(i.getRepository().getId(), 1L, Long::sum);
        }

        List<RepoComparisonItem> comparison = new ArrayList<>();
        List<MostActiveProject> activeProjects = new ArrayList<>();

        for (RepositoryEntity repo : repos) {
            long rc = commitsByRepo.getOrDefault(repo.getId(), 0L);
            long rp = prsByRepo.getOrDefault(repo.getId(), 0L);
            long rmp = mergedPrsByRepo.getOrDefault(repo.getId(), 0L);
            long ri = issuesByRepo.getOrDefault(repo.getId(), 0L);
            long rrel = releaseRepository.countByRepositoryId(repo.getId());
            long score = rc + (rp * 2) + ri;

            comparison.add(new RepoComparisonItem(repo.getId(), repo.getFullName(), rc, rp, rmp, ri, rrel));
            activeProjects.add(new MostActiveProject(repo.getId(), repo.getFullName(), repo.getLanguage(), score, rc, rp, ri));
        }

        comparison.sort(Comparator.comparingLong(RepoComparisonItem::commits).reversed());
        activeProjects.sort(Comparator.comparingLong(MostActiveProject::totalActivityScore).reversed());

        if (comparison.size() > 8) {
            comparison = comparison.subList(0, 8);
        }
        if (activeProjects.size() > 8) {
            activeProjects = activeProjects.subList(0, 8);
        }

        return new AnalyticsOverviewDto(
                window.label(),
                window.startDate().toString(),
                window.endDate().toString(),
                commits.size(),
                totalPrs,
                mergedPrs,
                mergeRate,
                issues.size(),
                closedIssues.size(),
                avgResolutionHours,
                langDist,
                repoGrowth,
                comparison,
                activeProjects
        );
    }

    @Transactional(readOnly = true)
    public CommitAnalyticsDto getCommitAnalytics(Long userId, String range, LocalDate startDate, LocalDate endDate) {
        DateWindow window = resolveWindow(range, startDate, endDate);
        List<CommitEntity> commits = filterCommits(commitRepository.findByUserIdSince(userId, window.startInstant()), window);

        Map<String, Long> daily = new LinkedHashMap<>();
        long totalDays = ChronoUnit.DAYS.between(window.startDate(), window.endDate()) + 1;
        for (long i = 0; i < totalDays; i++) {
            daily.put(window.startDate().plusDays(i).toString(), 0L);
        }

        Map<String, Long> monthly = new LinkedHashMap<>();
        Map<DayOfWeek, Long> weekday = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek dow : DayOfWeek.values()) {
            weekday.put(dow, 0L);
        }

        for (CommitEntity c : commits) {
            ZonedDateTime zdt = c.getCommittedAt().atZone(ZoneOffset.UTC);
            String dayKey = zdt.toLocalDate().toString();
            daily.computeIfPresent(dayKey, (k, v) -> v + 1);

            String monthKey = YearMonth.from(zdt).toString();
            monthly.merge(monthKey, 1L, Long::sum);

            weekday.merge(zdt.getDayOfWeek(), 1L, Long::sum);
        }

        List<DailyCommitCount> dailyList = daily.entrySet().stream()
                .map(e -> new DailyCommitCount(e.getKey(), e.getValue()))
                .toList();
        List<MonthlyCommitCount> monthlyList = monthly.entrySet().stream()
                .map(e -> new MonthlyCommitCount(e.getKey(), e.getValue()))
                .toList();
        List<WeekdayCommitCount> weekdayList = Arrays.stream(DayOfWeek.values())
                .map(d -> new WeekdayCommitCount(d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), weekday.get(d)))
                .toList();

        return new CommitAnalyticsDto(
                window.startDate().toString(),
                window.endDate().toString(),
                commits.size(),
                dailyList,
                monthlyList,
                weekdayList
        );
    }

    @Transactional(readOnly = true)
    public ContributorAnalyticsDto getContributorAnalytics(Long userId, String range, LocalDate startDate, LocalDate endDate) {
        DateWindow window = resolveWindow(range, startDate, endDate);
        List<CommitEntity> commits = filterCommits(commitRepository.findByUserIdSince(userId, window.startInstant()), window);
        List<PullRequest> prs = filterPrs(pullRequestRepository.findByUserIdSince(userId, window.startInstant()), window);
        List<Issue> issues = filterIssues(issueRepository.findByUserIdSince(userId, window.startInstant()), window);

        Map<Long, long[]> counts = new HashMap<>(); // [0]=commits, [1]=prs, [2]=issues
        for (CommitEntity c : commits) {
            if (c.getContributor() != null) {
                counts.computeIfAbsent(c.getContributor().getId(), k -> new long[3])[0]++;
            }
        }
        for (PullRequest pr : prs) {
            if (pr.getContributor() != null) {
                counts.computeIfAbsent(pr.getContributor().getId(), k -> new long[3])[1]++;
            }
        }
        for (Issue issue : issues) {
            if (issue.getContributor() != null) {
                counts.computeIfAbsent(issue.getContributor().getId(), k -> new long[3])[2]++;
            }
        }

        List<Contributor> allContribs = contributorRepository.findByUserId(userId);
        List<ContributorActivityItem> items = new ArrayList<>();
        for (Contributor c : allContribs) {
            long[] arr = counts.getOrDefault(c.getId(), new long[3]);
            if (arr[0] > 0 || arr[1] > 0 || arr[2] > 0) {
                items.add(new ContributorActivityItem(
                        c.getId(), c.getUsername(), c.getFullName(), c.getAvatarUrl(), arr[0], arr[1], arr[2]));
            }
        }
        items.sort(Comparator.comparingLong((ContributorActivityItem a) -> a.commitsInRange() + a.prsInRange() * 2 + a.issuesInRange()).reversed());
        if (items.size() > 15) {
            items = items.subList(0, 15);
        }

        return new ContributorAnalyticsDto(
                window.startDate().toString(),
                window.endDate().toString(),
                items.size(),
                items
        );
    }

    private List<RepoGrowthPoint> computeRepositoryGrowth(List<RepositoryEntity> repos) {
        Map<YearMonth, Long> byMonth = new TreeMap<>();
        for (RepositoryEntity repo : repos) {
            Instant created = repo.getGithubCreatedAt() != null ? repo.getGithubCreatedAt() : repo.getCreatedAt();
            if (created != null) {
                YearMonth ym = YearMonth.from(created.atZone(ZoneOffset.UTC));
                byMonth.merge(ym, 1L, Long::sum);
            }
        }
        List<RepoGrowthPoint> points = new ArrayList<>();
        long cumulative = 0L;
        for (Map.Entry<YearMonth, Long> entry : byMonth.entrySet()) {
            cumulative += entry.getValue();
            points.add(new RepoGrowthPoint(entry.getKey().toString(), entry.getValue(), cumulative));
        }
        return points;
    }

    private List<CommitEntity> filterCommits(List<CommitEntity> list, DateWindow window) {
        return list.stream()
                .filter(c -> !c.getCommittedAt().isAfter(window.endInstant()))
                .toList();
    }

    private List<PullRequest> filterPrs(List<PullRequest> list, DateWindow window) {
        return list.stream()
                .filter(p -> !p.getGithubCreatedAt().isAfter(window.endInstant()))
                .toList();
    }

    private List<Issue> filterIssues(List<Issue> list, DateWindow window) {
        return list.stream()
                .filter(i -> !i.getGithubCreatedAt().isAfter(window.endInstant()))
                .toList();
    }

    private DateWindow resolveWindow(String range, LocalDate startDate, LocalDate endDate) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (startDate != null && endDate != null && !endDate.isBefore(startDate)) {
            return new DateWindow("custom", startDate, endDate);
        }
        return switch (range != null ? range.toLowerCase() : "30d") {
            case "7d" -> new DateWindow("7d", today.minusDays(6), today);
            case "90d" -> new DateWindow("90d", today.minusDays(89), today);
            case "12m" -> new DateWindow("12m", today.minusMonths(12).plusDays(1), today);
            default -> new DateWindow("30d", today.minusDays(29), today);
        };
    }

    private record DateWindow(String label, LocalDate startDate, LocalDate endDate) {
        Instant startInstant() {
            return startDate.atStartOfDay(ZoneOffset.UTC).toInstant();
        }

        Instant endInstant() {
            return endDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        }
    }
}

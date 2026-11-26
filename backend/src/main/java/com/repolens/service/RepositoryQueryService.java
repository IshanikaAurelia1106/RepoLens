package com.repolens.service;

import com.repolens.dto.*;
import com.repolens.dto.RepositoryDetailDto.ActivitySeriesPoint;
import com.repolens.dto.RepositoryDetailDto.ContributorSummary;
import com.repolens.entity.*;
import com.repolens.exception.ResourceNotFoundException;
import com.repolens.repository.*;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RepositoryQueryService {

    private final RepositoryJpaRepository repositoryJpaRepository;
    private final CommitRepository commitRepository;
    private final RepositoryContributorRepository repositoryContributorRepository;
    private final IssueRepository issueRepository;
    private final PullRequestRepository pullRequestRepository;
    private final ReleaseRepository releaseRepository;
    private final DependencyRepository dependencyRepository;
    private final DeveloperActivityService activityService;

    public RepositoryQueryService(
            RepositoryJpaRepository repositoryJpaRepository,
            CommitRepository commitRepository,
            RepositoryContributorRepository repositoryContributorRepository,
            IssueRepository issueRepository,
            PullRequestRepository pullRequestRepository,
            ReleaseRepository releaseRepository,
            DependencyRepository dependencyRepository,
            DeveloperActivityService activityService) {
        this.repositoryJpaRepository = repositoryJpaRepository;
        this.commitRepository = commitRepository;
        this.repositoryContributorRepository = repositoryContributorRepository;
        this.issueRepository = issueRepository;
        this.pullRequestRepository = pullRequestRepository;
        this.releaseRepository = releaseRepository;
        this.dependencyRepository = dependencyRepository;
        this.activityService = activityService;
    }

    @Transactional(readOnly = true)
    public PagedResponse<RepositoryDto> listRepositories(
            Long userId,
            String search,
            String owner,
            String language,
            Boolean starred,
            Boolean archived,
            String sortBy,
            int page,
            int size) {

        Specification<RepositoryEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("user").get("id"), userId));
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern)
                ));
            }
            if (owner != null && !owner.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("ownerLogin")), owner.trim().toLowerCase()));
            }
            if (language != null && !language.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("language")), language.trim().toLowerCase()));
            }
            if (starred != null) {
                predicates.add(cb.equal(root.get("isStarred"), starred));
            }
            if (archived != null) {
                predicates.add(cb.equal(root.get("isArchived"), archived));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Sort sort = switch (sortBy != null ? sortBy : "activity") {
            case "stars" -> Sort.by(Sort.Direction.DESC, "starsCount").and(Sort.by(Sort.Direction.ASC, "name"));
            case "forks" -> Sort.by(Sort.Direction.DESC, "forksCount").and(Sort.by(Sort.Direction.ASC, "name"));
            case "name" -> Sort.by(Sort.Direction.ASC, "name");
            default -> Sort.by(Sort.Direction.DESC, "pushedAt").and(Sort.by(Sort.Direction.DESC, "starsCount"));
        };

        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), sort);
        Page<RepositoryDto> result = repositoryJpaRepository.findAll(spec, pageable).map(this::toDto);
        return PagedResponse.from(result);
    }

    @Transactional(readOnly = true)
    public Map<String, List<String>> getFilterOptions(Long userId) {
        return Map.of(
                "owners", repositoryJpaRepository.findDistinctOwnersByUserId(userId),
                "languages", repositoryJpaRepository.findDistinctLanguagesByUserId(userId)
        );
    }

    @Transactional(readOnly = true)
    public RepositoryDetailDto getRepositoryDetail(Long userId, Long repositoryId) {
        RepositoryEntity repo = repositoryJpaRepository.findByIdAndUserId(repositoryId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Repository not found."));

        long commitsCount = commitRepository.countByRepositoryId(repo.getId());
        List<RepositoryContributor> repoContribs = repositoryContributorRepository.findByRepositoryIdOrderByCommitsDesc(repo.getId());
        long openIssues = issueRepository.countByRepositoryIdAndStateIgnoreCase(repo.getId(), "OPEN");
        long closedIssues = issueRepository.countByRepositoryIdAndStateIgnoreCase(repo.getId(), "CLOSED");
        long totalPrs = pullRequestRepository.countByRepositoryId(repo.getId());
        long mergedPrs = pullRequestRepository.countByRepositoryIdAndMergedTrue(repo.getId());
        long releasesCount = releaseRepository.countByRepositoryId(repo.getId());
        long dependenciesCount = dependencyRepository.countByRepositoryId(repo.getId());

        LocalDate end = LocalDate.now(ZoneOffset.UTC);
        LocalDate start = end.minusDays(29);
        Instant since = start.atStartOfDay(ZoneOffset.UTC).toInstant();
        Map<String, Long> dailyBuckets = new LinkedHashMap<>();
        for (int i = 0; i < 30; i++) {
            dailyBuckets.put(start.plusDays(i).toString(), 0L);
        }
        for (CommitEntity c : commitRepository.findByRepositoryIdSince(repo.getId(), since)) {
            String key = c.getCommittedAt().atZone(ZoneOffset.UTC).toLocalDate().toString();
            dailyBuckets.computeIfPresent(key, (k, v) -> v + 1);
        }
        List<ActivitySeriesPoint> series = dailyBuckets.entrySet().stream()
                .map(e -> new ActivitySeriesPoint(e.getKey(), e.getValue()))
                .toList();

        List<ContributorSummary> topContribs = repoContribs.stream()
                .limit(10)
                .map(rc -> new ContributorSummary(
                        rc.getContributor().getId(),
                        rc.getContributor().getUsername(),
                        rc.getContributor().getFullName(),
                        rc.getContributor().getAvatarUrl(),
                        rc.getCommitsCount(),
                        rc.getPullRequestsCount(),
                        rc.getIssuesCount()
                ))
                .toList();

        return new RepositoryDetailDto(
                toDto(repo),
                commitsCount,
                repoContribs.size(),
                openIssues,
                closedIssues,
                totalPrs,
                mergedPrs,
                releasesCount,
                dependenciesCount,
                series,
                topContribs
        );
    }

    @Transactional(readOnly = true)
    public PagedResponse<CommitDto> getRepositoryCommits(Long userId, Long repositoryId, String search, int page, int size) {
        ensureRepoOwnership(userId, repositoryId);
        return activityService.listCommits(userId, repositoryId, null, search, null, null, page, size);
    }

    @Transactional(readOnly = true)
    public List<ContributorSummary> getRepositoryContributors(Long userId, Long repositoryId) {
        ensureRepoOwnership(userId, repositoryId);
        return repositoryContributorRepository.findByRepositoryIdOrderByCommitsDesc(repositoryId).stream()
                .map(rc -> new ContributorSummary(
                        rc.getContributor().getId(),
                        rc.getContributor().getUsername(),
                        rc.getContributor().getFullName(),
                        rc.getContributor().getAvatarUrl(),
                        rc.getCommitsCount(),
                        rc.getPullRequestsCount(),
                        rc.getIssuesCount()
                ))
                .toList();
    }

    private void ensureRepoOwnership(Long userId, Long repositoryId) {
        repositoryJpaRepository.findByIdAndUserId(repositoryId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Repository not found."));
    }

    public RepositoryDto toDto(RepositoryEntity r) {
        return new RepositoryDto(
                r.getId(),
                r.getGithubRepoId(),
                r.getName(),
                r.getFullName(),
                r.getOwnerLogin(),
                r.getOwnerAvatarUrl(),
                r.getDescription(),
                r.getHtmlUrl(),
                r.getDefaultBranch(),
                r.getLanguage(),
                r.getStarsCount(),
                r.getForksCount(),
                r.getWatchersCount(),
                r.getOpenIssuesCount(),
                r.isPrivate(),
                r.isStarred(),
                r.isArchived(),
                r.isFork(),
                r.getPushedAt(),
                r.getLastSyncedAt(),
                r.getSyncStatus(),
                r.getDependenciesStatus(),
                r.getDependenciesMessage()
        );
    }
}

package com.repolens.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.repolens.dto.*;
import com.repolens.dto.ContributorDetailDto.ContributionTrendPoint;
import com.repolens.dto.ContributorDetailDto.RepoBreakdown;
import com.repolens.dto.IssueDto.LabelDto;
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
public class DeveloperActivityService {

    private final ContributorRepository contributorRepository;
    private final RepositoryContributorRepository repositoryContributorRepository;
    private final IssueRepository issueRepository;
    private final PullRequestRepository pullRequestRepository;
    private final CommitRepository commitRepository;
    private final ReleaseRepository releaseRepository;
    private final DependencyRepository dependencyRepository;
    private final GithubAccountRepository githubAccountRepository;
    private final RepositoryJpaRepository repositoryJpaRepository;
    private final ObjectMapper objectMapper;

    public DeveloperActivityService(
            ContributorRepository contributorRepository,
            RepositoryContributorRepository repositoryContributorRepository,
            IssueRepository issueRepository,
            PullRequestRepository pullRequestRepository,
            CommitRepository commitRepository,
            ReleaseRepository releaseRepository,
            DependencyRepository dependencyRepository,
            GithubAccountRepository githubAccountRepository,
            RepositoryJpaRepository repositoryJpaRepository,
            ObjectMapper objectMapper) {
        this.contributorRepository = contributorRepository;
        this.repositoryContributorRepository = repositoryContributorRepository;
        this.issueRepository = issueRepository;
        this.pullRequestRepository = pullRequestRepository;
        this.commitRepository = commitRepository;
        this.releaseRepository = releaseRepository;
        this.dependencyRepository = dependencyRepository;
        this.githubAccountRepository = githubAccountRepository;
        this.repositoryJpaRepository = repositoryJpaRepository;
        this.objectMapper = objectMapper;
    }

    // --- Contributors ---

    @Transactional(readOnly = true)
    public PagedResponse<ContributorDto> listContributors(
            Long userId, String search, Long repositoryId, String sortBy, int page, int size) {
        Set<Long> repoContributorIds = null;
        if (repositoryId != null) {
            repoContributorIds = new HashSet<>();
            for (RepositoryContributor rc : repositoryContributorRepository.findByRepositoryIdOrderByCommitsDesc(repositoryId)) {
                repoContributorIds.add(rc.getContributor().getId());
            }
            if (repoContributorIds.isEmpty()) {
                return new PagedResponse<>(List.of(), page, size, 0, 0, true);
            }
        }

        Set<Long> filterIds = repoContributorIds;
        Specification<Contributor> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("user").get("id"), userId));
            if (filterIds != null) {
                predicates.add(root.get("id").in(filterIds));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("username")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("fullName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("email"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Sort sort = switch (sortBy != null ? sortBy : "commits") {
            case "prs" -> Sort.by(Sort.Direction.DESC, "totalPullRequests");
            case "issues" -> Sort.by(Sort.Direction.DESC, "totalIssuesCreated");
            case "recent" -> Sort.by(Sort.Direction.DESC, "lastContributionAt");
            case "name" -> Sort.by(Sort.Direction.ASC, "username");
            default -> Sort.by(Sort.Direction.DESC, "totalCommits");
        };

        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), sort);
        Page<ContributorDto> result = contributorRepository.findAll(spec, pageable).map(this::toContributorDto);
        return PagedResponse.from(result);
    }

    @Transactional(readOnly = true)
    public ContributorDetailDto getContributorDetail(Long userId, Long contributorId) {
        Contributor contributor = contributorRepository.findByIdAndUserId(contributorId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Contributor not found."));

        List<RepositoryContributor> memberships = repositoryContributorRepository.findByContributorIdOrderByCommitsDesc(contributorId);
        List<RepoBreakdown> repoBreakdowns = memberships.stream()
                .map(rc -> new RepoBreakdown(
                        rc.getRepository().getId(),
                        rc.getRepository().getFullName(),
                        rc.getRepository().getLanguage(),
                        rc.getCommitsCount(),
                        rc.getPullRequestsCount(),
                        rc.getIssuesCount(),
                        rc.getLastContributionAt()
                ))
                .toList();

        LocalDate end = LocalDate.now(ZoneOffset.UTC);
        LocalDate start = end.minusDays(29);
        Instant since = start.atStartOfDay(ZoneOffset.UTC).toInstant();
        Map<String, Long> trendBuckets = new LinkedHashMap<>();
        for (int i = 0; i < 30; i++) {
            trendBuckets.put(start.plusDays(i).toString(), 0L);
        }
        for (CommitEntity c : commitRepository.findByContributorIdSince(contributorId, since)) {
            String day = c.getCommittedAt().atZone(ZoneOffset.UTC).toLocalDate().toString();
            trendBuckets.computeIfPresent(day, (k, v) -> v + 1);
        }
        List<ContributionTrendPoint> trend = trendBuckets.entrySet().stream()
                .map(e -> new ContributionTrendPoint(e.getKey(), e.getValue()))
                .toList();

        List<CommitDto> recentCommits = listCommits(userId, null, contributorId, null, null, null, 0, 10).content();

        return new ContributorDetailDto(toContributorDto(contributor), repoBreakdowns, trend, recentCommits);
    }

    // --- Issues ---

    @Transactional(readOnly = true)
    public PagedResponse<IssueDto> listIssues(
            Long userId,
            String state,
            Long repositoryId,
            String label,
            Boolean assignedToMe,
            Boolean unassigned,
            String search,
            int page,
            int size) {

        String myLogin = githubAccountRepository.findByUserId(userId)
                .map(GithubAccount::getLogin)
                .orElse(null);

        Specification<Issue> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("repository").get("user").get("id"), userId));
            if (repositoryId != null) {
                predicates.add(cb.equal(root.get("repository").get("id"), repositoryId));
            }
            if (state != null && !state.isBlank() && !"ALL".equalsIgnoreCase(state)) {
                predicates.add(cb.equal(cb.upper(root.get("state")), state.trim().toUpperCase()));
            }
            if (Boolean.TRUE.equals(unassigned)) {
                predicates.add(cb.or(
                        cb.isNull(root.get("assigneesJson")),
                        cb.equal(root.get("assigneesJson"), "[]"),
                        cb.equal(root.get("assigneesJson"), "")
                ));
            }
            if (Boolean.TRUE.equals(assignedToMe) && myLogin != null) {
                predicates.add(cb.like(cb.lower(cb.coalesce(root.get("assigneesJson"), "")),
                        "%\"" + myLogin.toLowerCase() + "\"%"));
            } else if (Boolean.TRUE.equals(assignedToMe) && myLogin == null) {
                predicates.add(cb.disjunction());
            }
            if (label != null && !label.isBlank()) {
                predicates.add(cb.like(cb.lower(cb.coalesce(root.get("labelsJson"), "")),
                        "%" + label.trim().toLowerCase() + "%"));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("authorLogin"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "githubUpdatedAt"));
        return PagedResponse.from(issueRepository.findAll(spec, pageable).map(this::toIssueDto));
    }

    @Transactional(readOnly = true)
    public IssueDto getIssueDetail(Long userId, Long issueId) {
        Issue issue = issueRepository.findByIdAndRepositoryUserId(issueId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Issue not found."));
        return toIssueDto(issue);
    }

    // --- Pull Requests ---

    @Transactional(readOnly = true)
    public PagedResponse<PullRequestDto> listPullRequests(
            Long userId,
            String status,
            Boolean draft,
            Long repositoryId,
            String author,
            String search,
            int page,
            int size) {

        Specification<PullRequest> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("repository").get("user").get("id"), userId));
            if (repositoryId != null) {
                predicates.add(cb.equal(root.get("repository").get("id"), repositoryId));
            }
            if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
                if ("MERGED".equalsIgnoreCase(status)) {
                    predicates.add(cb.isTrue(root.get("merged")));
                } else {
                    predicates.add(cb.equal(cb.upper(root.get("state")), status.trim().toUpperCase()));
                }
            }
            if (draft != null) {
                predicates.add(cb.equal(root.get("draft"), draft));
            }
            if (author != null && !author.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("authorLogin")), author.trim().toLowerCase()));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("authorLogin"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("headBranch"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "githubUpdatedAt"));
        return PagedResponse.from(pullRequestRepository.findAll(spec, pageable).map(this::toPrDto));
    }

    @Transactional(readOnly = true)
    public PullRequestDto getPullRequestDetail(Long userId, Long prId) {
        PullRequest pr = pullRequestRepository.findByIdAndRepositoryUserId(prId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Pull request not found."));
        return toPrDto(pr);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPullRequestSummary(Long userId) {
        long total = pullRequestRepository.countByRepositoryUserId(userId);
        long open = pullRequestRepository.countByRepositoryUserIdAndStateIgnoreCase(userId, "OPEN");
        long merged = pullRequestRepository.countByRepositoryUserIdAndMergedTrue(userId);
        long closed = pullRequestRepository.countByRepositoryUserIdAndStateIgnoreCase(userId, "CLOSED");
        double mergeRate = total > 0 ? Math.round((merged * 1000.0) / total) / 10.0 : 0.0;
        return Map.of(
                "total", total,
                "open", open,
                "merged", merged,
                "closedUnmerged", closed,
                "mergeRatePercent", mergeRate
        );
    }

    // --- Commits ---

    @Transactional(readOnly = true)
    public PagedResponse<CommitDto> listCommits(
            Long userId,
            Long repositoryId,
            Long contributorId,
            String search,
            Instant from,
            Instant to,
            int page,
            int size) {

        Specification<CommitEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("repository").get("user").get("id"), userId));
            if (repositoryId != null) {
                predicates.add(cb.equal(root.get("repository").get("id"), repositoryId));
            }
            if (contributorId != null) {
                predicates.add(cb.equal(root.get("contributor").get("id"), contributorId));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("committedAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("committedAt"), to));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("message")), pattern),
                        cb.like(cb.lower(root.get("sha")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("authorLogin"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("authorName"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "committedAt"));
        return PagedResponse.from(commitRepository.findAll(spec, pageable).map(this::toCommitDto));
    }

    // --- Releases ---

    @Transactional(readOnly = true)
    public PagedResponse<ReleaseDto> listReleases(
            Long userId, Long repositoryId, Boolean prerelease, String search, int page, int size) {
        Specification<ReleaseEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("repository").get("user").get("id"), userId));
            if (repositoryId != null) {
                predicates.add(cb.equal(root.get("repository").get("id"), repositoryId));
            }
            if (prerelease != null) {
                predicates.add(cb.equal(root.get("prerelease"), prerelease));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("name"), "")), pattern),
                        cb.like(cb.lower(root.get("tagName")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("body"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "publishedAt").and(Sort.by(Sort.Direction.DESC, "id")));
        return PagedResponse.from(releaseRepository.findAll(spec, pageable).map(this::toReleaseDto));
    }

    // --- Dependencies ---

    @Transactional(readOnly = true)
    public Map<String, Object> listDependencies(
            Long userId, Long repositoryId, String ecosystem, String dependencyType, String search, int page, int size) {
        Specification<DependencyEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("repository").get("user").get("id"), userId));
            if (repositoryId != null) {
                predicates.add(cb.equal(root.get("repository").get("id"), repositoryId));
            }
            if (ecosystem != null && !ecosystem.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("ecosystem")), ecosystem.trim().toLowerCase()));
            }
            if (dependencyType != null && !dependencyType.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("dependencyType")), dependencyType.trim().toUpperCase()));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("packageName")), pattern),
                        cb.like(cb.lower(root.get("manifestPath")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.ASC, "packageName"));
        PagedResponse<DependencyDto> paged = PagedResponse.from(dependencyRepository.findAll(spec, pageable).map(this::toDependencyDto));

        List<String> ecosystems = dependencyRepository.findDistinctEcosystemsByUserId(userId);
        List<Map<String, Object>> unavailableRepos = repositoryJpaRepository.findByUserId(userId).stream()
                .filter(r -> repositoryId == null || r.getId().equals(repositoryId))
                .filter(r -> !"AVAILABLE".equals(r.getDependenciesStatus()))
                .map(r -> Map.<String, Object>of(
                        "repositoryId", r.getId(),
                        "fullName", r.getFullName(),
                        "status", r.getDependenciesStatus(),
                        "message", r.getDependenciesMessage() != null ? r.getDependenciesMessage()
                                : "GitHub dependency information unavailable."
                ))
                .toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dependencies", paged);
        result.put("ecosystems", ecosystems);
        result.put("unavailableRepositories", unavailableRepos);
        return result;
    }

    // --- Mappers ---

    public ContributorDto toContributorDto(Contributor c) {
        List<RepositoryContributor> memberships = repositoryContributorRepository.findByContributorIdOrderByCommitsDesc(c.getId());
        String topRepoName = memberships.isEmpty() ? null : memberships.get(0).getRepository().getFullName();
        Long topRepoId = memberships.isEmpty() ? null : memberships.get(0).getRepository().getId();
        return new ContributorDto(
                c.getId(),
                c.getGithubUserId(),
                c.getUsername(),
                c.getFullName(),
                c.getEmail(),
                c.getAvatarUrl(),
                c.getProfileUrl(),
                c.getTotalCommits(),
                c.getTotalPullRequests(),
                c.getTotalIssuesCreated(),
                topRepoName,
                topRepoId,
                c.getLastContributionAt()
        );
    }

    public IssueDto toIssueDto(Issue i) {
        return new IssueDto(
                i.getId(),
                i.getRepository().getId(),
                i.getRepository().getFullName(),
                i.getIssueNumber(),
                i.getTitle(),
                i.getBody(),
                i.getState(),
                i.getAuthorLogin(),
                i.getAuthorAvatarUrl(),
                parseAssignees(i.getAssigneesJson()),
                parseLabels(i.getLabelsJson()),
                i.getCommentsCount(),
                i.getHtmlUrl(),
                i.getGithubCreatedAt(),
                i.getGithubUpdatedAt(),
                i.getClosedAt()
        );
    }

    public PullRequestDto toPrDto(PullRequest pr) {
        return new PullRequestDto(
                pr.getId(),
                pr.getRepository().getId(),
                pr.getRepository().getFullName(),
                pr.getPrNumber(),
                pr.getTitle(),
                pr.getBody(),
                pr.getState(),
                pr.isDraft(),
                pr.isMerged(),
                pr.getReviewStatus(),
                pr.getAuthorLogin(),
                pr.getAuthorAvatarUrl(),
                pr.getHeadBranch(),
                pr.getBaseBranch(),
                pr.getHtmlUrl(),
                pr.getGithubCreatedAt(),
                pr.getGithubUpdatedAt(),
                pr.getMergedAt(),
                pr.getClosedAt()
        );
    }

    public CommitDto toCommitDto(CommitEntity c) {
        String sha = c.getSha();
        String shortSha = sha != null && sha.length() >= 7 ? sha.substring(0, 7) : sha;
        return new CommitDto(
                c.getId(),
                c.getRepository().getId(),
                c.getRepository().getFullName(),
                sha,
                shortSha,
                c.getMessage(),
                c.getAuthorName(),
                c.getAuthorEmail(),
                c.getAuthorLogin(),
                c.getAuthorAvatarUrl(),
                c.getBranchName(),
                c.getHtmlUrl(),
                c.getCommittedAt()
        );
    }

    public ReleaseDto toReleaseDto(ReleaseEntity r) {
        return new ReleaseDto(
                r.getId(),
                r.getRepository().getId(),
                r.getRepository().getFullName(),
                r.getGithubReleaseId(),
                r.getName(),
                r.getTagName(),
                r.getAuthorLogin(),
                r.getAuthorAvatarUrl(),
                r.getBody(),
                r.isDraft(),
                r.isPrerelease(),
                r.isLatest(),
                r.getHtmlUrl(),
                r.getPublishedAt()
        );
    }

    public DependencyDto toDependencyDto(DependencyEntity d) {
        return new DependencyDto(
                d.getId(),
                d.getRepository().getId(),
                d.getRepository().getFullName(),
                d.getPackageName(),
                d.getVersionSpec(),
                d.getEcosystem(),
                d.getManifestPath(),
                d.getDependencyType(),
                d.getVulnerabilityStatus(),
                d.getVulnerabilitySummary()
        );
    }

    private List<String> parseAssignees(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<LabelDto> parseLabels(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }
}

package com.repolens.repository;

import com.repolens.entity.PullRequest;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PullRequestRepository extends JpaRepository<PullRequest, Long>, JpaSpecificationExecutor<PullRequest> {

    Optional<PullRequest> findByIdAndRepositoryUserId(Long id, Long userId);

    Optional<PullRequest> findByRepositoryIdAndPrNumber(Long repositoryId, int prNumber);

    long countByRepositoryUserId(Long userId);

    long countByRepositoryUserIdAndMergedTrue(Long userId);

    long countByRepositoryUserIdAndStateIgnoreCase(Long userId, String state);

    long countByRepositoryId(Long repositoryId);

    long countByRepositoryIdAndMergedTrue(Long repositoryId);

    @Query("SELECT pr FROM PullRequest pr JOIN FETCH pr.repository r WHERE r.user.id = :userId ORDER BY pr.githubUpdatedAt DESC")
    Page<PullRequest> findRecentByUserId(@Param("userId") Long userId, Pageable pageable);

    @Query("SELECT pr FROM PullRequest pr JOIN FETCH pr.repository r WHERE r.user.id = :userId AND pr.githubCreatedAt >= :since ORDER BY pr.githubCreatedAt ASC")
    List<PullRequest> findByUserIdSince(@Param("userId") Long userId, @Param("since") Instant since);
}

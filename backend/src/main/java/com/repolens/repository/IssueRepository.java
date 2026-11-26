package com.repolens.repository;

import com.repolens.entity.Issue;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IssueRepository extends JpaRepository<Issue, Long>, JpaSpecificationExecutor<Issue> {

    Optional<Issue> findByIdAndRepositoryUserId(Long id, Long userId);

    Optional<Issue> findByRepositoryIdAndIssueNumber(Long repositoryId, int issueNumber);

    long countByRepositoryUserId(Long userId);

    long countByRepositoryUserIdAndStateIgnoreCase(Long userId, String state);

    long countByRepositoryIdAndStateIgnoreCase(Long repositoryId, String state);

    long countByRepositoryId(Long repositoryId);

    @Query("SELECT i FROM Issue i JOIN FETCH i.repository r WHERE r.user.id = :userId ORDER BY i.githubUpdatedAt DESC")
    Page<Issue> findRecentByUserId(@Param("userId") Long userId, Pageable pageable);

    @Query("SELECT i FROM Issue i JOIN FETCH i.repository r WHERE r.user.id = :userId AND i.githubCreatedAt >= :since ORDER BY i.githubCreatedAt ASC")
    List<Issue> findByUserIdSince(@Param("userId") Long userId, @Param("since") Instant since);

    @Query("SELECT i FROM Issue i WHERE i.repository.user.id = :userId AND i.closedAt IS NOT NULL AND i.githubCreatedAt >= :since")
    List<Issue> findClosedByUserIdSince(@Param("userId") Long userId, @Param("since") Instant since);
}

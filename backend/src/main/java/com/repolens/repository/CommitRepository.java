package com.repolens.repository;

import com.repolens.entity.CommitEntity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CommitRepository extends JpaRepository<CommitEntity, Long>, JpaSpecificationExecutor<CommitEntity> {

    Optional<CommitEntity> findByRepositoryIdAndSha(Long repositoryId, String sha);

    long countByRepositoryUserId(Long userId);

    long countByRepositoryId(Long repositoryId);

    @Query("SELECT c FROM CommitEntity c JOIN FETCH c.repository r WHERE r.user.id = :userId ORDER BY c.committedAt DESC")
    Page<CommitEntity> findRecentByUserId(@Param("userId") Long userId, Pageable pageable);

    @Query("SELECT c FROM CommitEntity c JOIN FETCH c.repository r WHERE r.user.id = :userId AND c.committedAt >= :since ORDER BY c.committedAt ASC")
    List<CommitEntity> findByUserIdSince(@Param("userId") Long userId, @Param("since") Instant since);

    @Query("SELECT c FROM CommitEntity c WHERE c.repository.id = :repoId AND c.committedAt >= :since ORDER BY c.committedAt ASC")
    List<CommitEntity> findByRepositoryIdSince(@Param("repoId") Long repoId, @Param("since") Instant since);

    @Query("SELECT c FROM CommitEntity c JOIN FETCH c.repository r WHERE c.contributor.id = :contributorId AND c.committedAt >= :since ORDER BY c.committedAt ASC")
    List<CommitEntity> findByContributorIdSince(@Param("contributorId") Long contributorId, @Param("since") Instant since);

    @Query("SELECT r.id, r.name, r.fullName, r.language, COUNT(c) FROM CommitEntity c JOIN c.repository r WHERE r.user.id = :userId AND c.committedAt >= :since GROUP BY r.id, r.name, r.fullName, r.language ORDER BY COUNT(c) DESC")
    List<Object[]> countRecentCommitsByRepository(@Param("userId") Long userId, @Param("since") Instant since);

    @Query("SELECT r.id, r.name, r.fullName, r.language, COUNT(c) FROM CommitEntity c JOIN c.repository r WHERE r.user.id = :userId GROUP BY r.id, r.name, r.fullName, r.language ORDER BY COUNT(c) DESC")
    List<Object[]> countTotalCommitsByRepository(@Param("userId") Long userId);
}

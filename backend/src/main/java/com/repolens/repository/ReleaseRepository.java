package com.repolens.repository;

import com.repolens.entity.ReleaseEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReleaseRepository extends JpaRepository<ReleaseEntity, Long>, JpaSpecificationExecutor<ReleaseEntity> {

    Optional<ReleaseEntity> findByRepositoryIdAndGithubReleaseId(Long repositoryId, Long githubReleaseId);

    long countByRepositoryUserId(Long userId);

    long countByRepositoryId(Long repositoryId);

    @Query("SELECT rel FROM ReleaseEntity rel JOIN FETCH rel.repository r WHERE r.user.id = :userId ORDER BY COALESCE(rel.publishedAt, rel.createdAt) DESC")
    Page<ReleaseEntity> findRecentByUserId(@Param("userId") Long userId, Pageable pageable);

    List<ReleaseEntity> findByRepositoryIdOrderByPublishedAtDesc(Long repositoryId);
}

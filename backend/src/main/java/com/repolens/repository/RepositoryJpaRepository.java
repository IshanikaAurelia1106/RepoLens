package com.repolens.repository;

import com.repolens.entity.RepositoryEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepositoryJpaRepository extends JpaRepository<RepositoryEntity, Long>, JpaSpecificationExecutor<RepositoryEntity> {

    Optional<RepositoryEntity> findByIdAndUserId(Long id, Long userId);

    Optional<RepositoryEntity> findByUserIdAndGithubRepoId(Long userId, Long githubRepoId);

    Optional<RepositoryEntity> findByUserIdAndFullNameIgnoreCase(Long userId, String fullName);

    Optional<RepositoryEntity> findFirstByFullNameIgnoreCase(String fullName);

    List<RepositoryEntity> findByUserId(Long userId);

    long countByUserId(Long userId);

    @Query("SELECT DISTINCT r.ownerLogin FROM RepositoryEntity r WHERE r.user.id = :userId ORDER BY r.ownerLogin ASC")
    List<String> findDistinctOwnersByUserId(@Param("userId") Long userId);

    @Query("SELECT DISTINCT r.language FROM RepositoryEntity r WHERE r.user.id = :userId AND r.language IS NOT NULL ORDER BY r.language ASC")
    List<String> findDistinctLanguagesByUserId(@Param("userId") Long userId);

    @Query("SELECT COALESCE(r.language, 'Other'), COUNT(r) FROM RepositoryEntity r WHERE r.user.id = :userId GROUP BY COALESCE(r.language, 'Other') ORDER BY COUNT(r) DESC")
    List<Object[]> countByLanguageForUser(@Param("userId") Long userId);
}

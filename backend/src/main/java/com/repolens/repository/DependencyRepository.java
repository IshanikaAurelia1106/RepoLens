package com.repolens.repository;

import com.repolens.entity.DependencyEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DependencyRepository extends JpaRepository<DependencyEntity, Long>, JpaSpecificationExecutor<DependencyEntity> {

    Optional<DependencyEntity> findByRepositoryIdAndPackageNameAndManifestPath(
            Long repositoryId, String packageName, String manifestPath);

    long countByRepositoryUserId(Long userId);

    long countByRepositoryId(Long repositoryId);

    @Modifying
    @Query("DELETE FROM DependencyEntity d WHERE d.repository.id = :repositoryId")
    void deleteByRepositoryId(@Param("repositoryId") Long repositoryId);

    @Query("SELECT DISTINCT d.ecosystem FROM DependencyEntity d WHERE d.repository.user.id = :userId ORDER BY d.ecosystem ASC")
    List<String> findDistinctEcosystemsByUserId(@Param("userId") Long userId);
}

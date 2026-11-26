package com.repolens.repository;

import com.repolens.entity.RepositoryContributor;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RepositoryContributorRepository extends JpaRepository<RepositoryContributor, Long> {

    Optional<RepositoryContributor> findByRepositoryIdAndContributorId(Long repositoryId, Long contributorId);

    @Query("SELECT rc FROM RepositoryContributor rc JOIN FETCH rc.contributor WHERE rc.repository.id = :repositoryId ORDER BY rc.commitsCount DESC")
    List<RepositoryContributor> findByRepositoryIdOrderByCommitsDesc(@Param("repositoryId") Long repositoryId);

    @Query("SELECT rc FROM RepositoryContributor rc JOIN FETCH rc.repository WHERE rc.contributor.id = :contributorId ORDER BY rc.commitsCount DESC")
    List<RepositoryContributor> findByContributorIdOrderByCommitsDesc(@Param("contributorId") Long contributorId);
}

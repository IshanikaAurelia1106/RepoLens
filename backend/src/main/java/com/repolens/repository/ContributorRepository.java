package com.repolens.repository;

import com.repolens.entity.Contributor;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ContributorRepository extends JpaRepository<Contributor, Long>, JpaSpecificationExecutor<Contributor> {
    Optional<Contributor> findByIdAndUserId(Long id, Long userId);
    Optional<Contributor> findByUserIdAndUsernameIgnoreCase(Long userId, String username);
    List<Contributor> findByUserId(Long userId);
    long countByUserId(Long userId);
}

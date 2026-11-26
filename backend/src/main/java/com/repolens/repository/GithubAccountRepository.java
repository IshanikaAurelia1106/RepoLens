package com.repolens.repository;

import com.repolens.entity.GithubAccount;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GithubAccountRepository extends JpaRepository<GithubAccount, Long> {
    Optional<GithubAccount> findByUserId(Long userId);
    Optional<GithubAccount> findByGithubUserId(Long githubUserId);
    Optional<GithubAccount> findByLoginIgnoreCase(String login);
}

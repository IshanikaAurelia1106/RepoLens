package com.repolens.repository;

import com.repolens.entity.SynchronizationLog;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SynchronizationLogRepository extends JpaRepository<SynchronizationLog, Long> {
    List<SynchronizationLog> findTop20ByUserIdOrderByStartedAtDesc(Long userId);
    Optional<SynchronizationLog> findTopByUserIdOrderByStartedAtDesc(Long userId);
    Optional<SynchronizationLog> findTopByUserIdAndStatusOrderByCompletedAtDesc(Long userId, String status);
}

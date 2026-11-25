package com.sece.leaderboard.repository;

import com.sece.leaderboard.entity.ArchivedPlatformPerformance;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArchivedPlatformPerformanceRepository extends JpaRepository<ArchivedPlatformPerformance, Long> {
    long countByWeekId(String weekId);
}

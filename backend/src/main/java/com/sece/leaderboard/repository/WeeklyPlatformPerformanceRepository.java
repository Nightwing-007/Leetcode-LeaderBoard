package com.sece.leaderboard.repository;

import com.sece.leaderboard.entity.WeeklyPlatformPerformance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface WeeklyPlatformPerformanceRepository extends JpaRepository<WeeklyPlatformPerformance, Long> {
    List<WeeklyPlatformPerformance> findByTrackingWeekWeekIdAndPlatformIdIn(String weekId, Collection<Integer> platformIds);
    List<WeeklyPlatformPerformance> findByTrackingWeekWeekId(String weekId);
    List<WeeklyPlatformPerformance> findByStudentIdAndTrackingWeekWeekId(Long studentId, String weekId);
    boolean existsByTrackingWeekWeekIdAndPlatformId(String weekId, Integer platformId);
    long deleteByTrackingWeekWeekIdAndPlatformIdIn(String weekId, Collection<Integer> platformIds);

    @Query("select distinct p.platform.id from WeeklyPlatformPerformance p")
    List<Integer> findDistinctPlatformIds();
}

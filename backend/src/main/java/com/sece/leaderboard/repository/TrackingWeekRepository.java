package com.sece.leaderboard.repository;

import com.sece.leaderboard.entity.TrackingWeek;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TrackingWeekRepository extends JpaRepository<TrackingWeek, String> {
    List<TrackingWeek> findByActiveTrueOrderByWeekDateAsc();
    Optional<TrackingWeek> findTopByActiveTrueOrderByWeekDateDesc();
    long countByActiveTrue();
}

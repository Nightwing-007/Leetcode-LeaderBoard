package com.sece.leaderboard.repository;

import com.sece.leaderboard.entity.PlatformScoreBand;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlatformScoreBandRepository extends JpaRepository<PlatformScoreBand, Long> {
    List<PlatformScoreBand> findByPlatformIdAndMetricKeyOrderByNormalizedScoreDesc(Integer platformId, String metricKey);
}

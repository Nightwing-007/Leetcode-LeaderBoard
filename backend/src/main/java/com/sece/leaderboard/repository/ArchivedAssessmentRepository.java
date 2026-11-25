package com.sece.leaderboard.repository;

import com.sece.leaderboard.entity.ArchivedAssessment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArchivedAssessmentRepository extends JpaRepository<ArchivedAssessment, Long> {
    long countByWeekId(String weekId);
}

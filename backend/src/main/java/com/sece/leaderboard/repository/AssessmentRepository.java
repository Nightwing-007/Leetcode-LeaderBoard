package com.sece.leaderboard.repository;

import com.sece.leaderboard.entity.Assessment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface AssessmentRepository extends JpaRepository<Assessment, Long> {
    List<Assessment> findByStudentId(Long studentId);
    List<Assessment> findByStudentIdInOrderByAssessmentDateDescIdDesc(Collection<Long> studentIds);
    java.util.Optional<Assessment> findTopByStudentIdOrderByAssessmentDateDescIdDesc(Long studentId);
    List<Assessment> findByTrackingWeekWeekId(String weekId);
    List<Assessment> findByTrackingWeekWeekIdAndPlatformIdIn(String weekId, java.util.Collection<Integer> platformIds);
    boolean existsByTrackingWeekWeekIdAndPlatformId(String weekId, Integer platformId);
    long deleteByTrackingWeekWeekIdAndPlatformIdIn(String weekId, java.util.Collection<Integer> platformIds);
    long deleteByStudentIdAndTrackingWeekWeekIdAndPlatformId(Long studentId, String weekId, Integer platformId);
    boolean existsByTrackingWeekActiveTrueAndPlatformPlatformNameIgnoreCase(String platformName);
    List<Assessment> findByStudentIdInAndTrackingWeekActiveTrueAndPlatformPlatformNameIgnoreCaseOrderByTrackingWeekWeekDateDescIdDesc(
            Collection<Long> studentIds, String platformName
    );
}

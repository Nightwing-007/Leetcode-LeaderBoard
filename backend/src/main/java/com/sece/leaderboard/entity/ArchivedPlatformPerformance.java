package com.sece.leaderboard.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.ZonedDateTime;

@Entity
@Table(name = "archived_platform_performance")
public class ArchivedPlatformPerformance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_performance_id", nullable = false)
    private Long sourcePerformanceId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "platform_id", nullable = false)
    private Integer platformId;

    @Column(name = "week_id", nullable = false, length = 10)
    private String weekId;

    @Column(name = "problems_solved")
    private Integer problemsSolved;

    @Column(precision = 10, scale = 2)
    private BigDecimal rating;

    @Column(name = "assessment_score", precision = 10, scale = 2)
    private BigDecimal assessmentScore;

    @Column(name = "global_rank")
    private Long globalRank;

    @Column(name = "assessment_rank")
    private Long assessmentRank;

    @Column(name = "contest_rating", precision = 10, scale = 2)
    private BigDecimal contestRating;

    @Column(name = "normalized_score", precision = 5, scale = 2)
    private BigDecimal normalizedScore;

    @Column(name = "updated_at")
    private ZonedDateTime updatedAt;

    @Column(name = "archived_at", nullable = false)
    private ZonedDateTime archivedAt = ZonedDateTime.now();

    protected ArchivedPlatformPerformance() {}

    public ArchivedPlatformPerformance(WeeklyPlatformPerformance performance, ZonedDateTime archivedAt) {
        this.sourcePerformanceId = performance.getId();
        this.studentId = performance.getStudent().getId();
        this.platformId = performance.getPlatform().getId();
        this.weekId = performance.getTrackingWeek().getWeekId();
        this.problemsSolved = performance.getProblemsSolved();
        this.rating = performance.getRating();
        this.assessmentScore = performance.getAssessmentScore();
        this.globalRank = performance.getGlobalRank();
        this.assessmentRank = performance.getAssessmentRank();
        this.contestRating = performance.getContestRating();
        this.normalizedScore = performance.getNormalizedScore();
        this.updatedAt = performance.getUpdatedAt();
        this.archivedAt = archivedAt;
    }
}

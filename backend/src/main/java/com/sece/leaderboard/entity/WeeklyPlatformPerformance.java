package com.sece.leaderboard.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.ZonedDateTime;

@Entity
@Table(name = "weekly_platform_performance",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_weekly_student_platform",
                columnNames = {"student_id", "platform_id", "week_id"}
        ),
        indexes = @Index(name = "idx_weekly_performance_week", columnList = "week_id, platform_id"))
public class WeeklyPlatformPerformance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "platform_id", nullable = false)
    private CodingPlatform platform;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "week_id", nullable = false)
    private TrackingWeek trackingWeek;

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

    @Column(name = "updated_at", nullable = false)
    private ZonedDateTime updatedAt = ZonedDateTime.now();

    protected WeeklyPlatformPerformance() {}

    public WeeklyPlatformPerformance(Student student, CodingPlatform platform, TrackingWeek trackingWeek,
                                     PlatformPerformance performance, BigDecimal normalizedScore) {
        this.student = student;
        this.platform = platform;
        this.trackingWeek = trackingWeek;
        updateFrom(performance, normalizedScore);
    }

    public void updateFrom(PlatformPerformance performance, BigDecimal normalizedScore) {
        this.problemsSolved = performance.getProblemsSolved();
        this.rating = performance.getRating();
        this.assessmentScore = performance.getAssessmentScore();
        this.globalRank = performance.getGlobalRank();
        this.assessmentRank = performance.getAssessmentRank();
        this.contestRating = performance.getContestRating();
        this.normalizedScore = normalizedScore;
        this.updatedAt = ZonedDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Student getStudent() {
        return student;
    }

    public CodingPlatform getPlatform() {
        return platform;
    }

    public TrackingWeek getTrackingWeek() {
        return trackingWeek;
    }

    public Integer getProblemsSolved() {
        return problemsSolved;
    }

    public BigDecimal getRating() {
        return rating;
    }

    public BigDecimal getAssessmentScore() {
        return assessmentScore;
    }

    public Long getGlobalRank() {
        return globalRank;
    }

    public Long getAssessmentRank() {
        return assessmentRank;
    }

    public BigDecimal getContestRating() {
        return contestRating;
    }

    public BigDecimal getNormalizedScore() {
        return normalizedScore;
    }

    public ZonedDateTime getUpdatedAt() {
        return updatedAt;
    }
}

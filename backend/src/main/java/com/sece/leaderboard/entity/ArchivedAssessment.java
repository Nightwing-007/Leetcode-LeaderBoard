package com.sece.leaderboard.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZonedDateTime;

@Entity
@Table(name = "archived_assessments")
public class ArchivedAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_assessment_id", nullable = false)
    private Long sourceAssessmentId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "platform_id", nullable = false)
    private Integer platformId;

    @Column(name = "week_id", nullable = false, length = 10)
    private String weekId;

    @Column(name = "assessment_name", nullable = false, length = 150)
    private String assessmentName;

    @Column(name = "assessment_date", nullable = false)
    private LocalDate assessmentDate;

    @Column(precision = 10, scale = 2)
    private BigDecimal score;

    @Column(precision = 10, scale = 2)
    private BigDecimal rating;

    @Column(name = "mcq_score", precision = 10, scale = 2)
    private BigDecimal mcqScore;

    @Column(name = "rank")
    private Long rank;

    @Column(name = "created_at")
    private ZonedDateTime createdAt;

    @Column(name = "archived_at", nullable = false)
    private ZonedDateTime archivedAt = ZonedDateTime.now();

    protected ArchivedAssessment() {}

    public ArchivedAssessment(Assessment assessment, ZonedDateTime archivedAt) {
        this.sourceAssessmentId = assessment.getId();
        this.studentId = assessment.getStudent().getId();
        this.platformId = assessment.getPlatform().getId();
        this.weekId = assessment.getTrackingWeek().getWeekId();
        this.assessmentName = assessment.getAssessmentName();
        this.assessmentDate = assessment.getAssessmentDate();
        this.score = assessment.getScore();
        this.rating = assessment.getRating();
        this.mcqScore = assessment.getMcqScore();
        this.rank = assessment.getRank();
        this.createdAt = assessment.getCreatedAt();
        this.archivedAt = archivedAt;
    }
}

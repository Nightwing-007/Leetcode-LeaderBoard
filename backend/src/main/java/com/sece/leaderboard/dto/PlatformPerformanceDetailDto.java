package com.sece.leaderboard.dto;

import java.math.BigDecimal;
import java.time.ZonedDateTime;

/**
 * Detailed metrics for a student on a specific platform (LeetCode, SkillRack, AtCoder, Codeforces, Digri).
 */
public class PlatformPerformanceDetailDto {
    private Integer platformId;
    private String platformName;
    private String platformUsername;
    private Integer problemsSolved;
    private BigDecimal rating;
    private BigDecimal assessmentScore;
    private Long globalRank;
    private Long assessmentRank;
    private BigDecimal contestRating;
    private BigDecimal normalizedScore;
    private ZonedDateTime updatedAt;

    public PlatformPerformanceDetailDto() {}

    public PlatformPerformanceDetailDto(Integer platformId, String platformName, String platformUsername,
                                        Integer problemsSolved, BigDecimal rating, BigDecimal assessmentScore,
                                        Long globalRank, Long assessmentRank, BigDecimal contestRating, ZonedDateTime updatedAt) {
        this(platformId, platformName, platformUsername, problemsSolved, rating, assessmentScore,
                globalRank, assessmentRank, contestRating, null, updatedAt);
    }

    public PlatformPerformanceDetailDto(Integer platformId, String platformName, String platformUsername,
                                        Integer problemsSolved, BigDecimal rating, BigDecimal assessmentScore,
                                        Long globalRank, Long assessmentRank, BigDecimal contestRating,
                                        BigDecimal normalizedScore, ZonedDateTime updatedAt) {
        this.platformId = platformId;
        this.platformName = platformName;
        this.platformUsername = platformUsername;
        this.problemsSolved = problemsSolved;
        this.rating = rating;
        this.assessmentScore = assessmentScore;
        this.globalRank = globalRank;
        this.assessmentRank = assessmentRank;
        this.contestRating = contestRating;
        this.normalizedScore = normalizedScore;
        this.updatedAt = updatedAt;
    }

    public Integer getPlatformId() {
        return platformId;
    }

    public void setPlatformId(Integer platformId) {
        this.platformId = platformId;
    }

    public String getPlatformName() {
        return platformName;
    }

    public void setPlatformName(String platformName) {
        this.platformName = platformName;
    }

    public String getPlatformUsername() {
        return platformUsername;
    }

    public void setPlatformUsername(String platformUsername) {
        this.platformUsername = platformUsername;
    }

    public Integer getProblemsSolved() {
        return problemsSolved;
    }

    public void setProblemsSolved(Integer problemsSolved) {
        this.problemsSolved = problemsSolved;
    }

    public BigDecimal getRating() {
        return rating;
    }

    public void setRating(BigDecimal rating) {
        this.rating = rating;
    }

    public BigDecimal getAssessmentScore() {
        return assessmentScore;
    }

    public void setAssessmentScore(BigDecimal assessmentScore) {
        this.assessmentScore = assessmentScore;
    }

    public Long getGlobalRank() {
        return globalRank;
    }

    public void setGlobalRank(Long globalRank) {
        this.globalRank = globalRank;
    }

    public Long getAssessmentRank() {
        return assessmentRank;
    }

    public void setAssessmentRank(Long assessmentRank) {
        this.assessmentRank = assessmentRank;
    }

    public BigDecimal getContestRating() {
        return contestRating;
    }

    public void setContestRating(BigDecimal contestRating) {
        this.contestRating = contestRating;
    }

    public BigDecimal getNormalizedScore() {
        return normalizedScore;
    }

    public void setNormalizedScore(BigDecimal normalizedScore) {
        this.normalizedScore = normalizedScore;
    }

    public ZonedDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(ZonedDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}

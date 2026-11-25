package com.sece.leaderboard.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "platform_score_bands",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_platform_score_band",
                columnNames = {"platform_id", "metric_key", "comparison_operator", "threshold_value"}
        ))
public class PlatformScoreBand {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "platform_id", nullable = false)
    private CodingPlatform platform;

    @Column(name = "metric_key", nullable = false, length = 40)
    private String metricKey;

    @Column(name = "comparison_operator", nullable = false, length = 3)
    private String comparisonOperator;

    @Column(name = "threshold_value", nullable = false, precision = 14, scale = 2)
    private BigDecimal thresholdValue;

    @Column(name = "normalized_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal normalizedScore;

    protected PlatformScoreBand() {}

    public PlatformScoreBand(CodingPlatform platform, String metricKey, String comparisonOperator,
                             BigDecimal thresholdValue, BigDecimal normalizedScore) {
        this.platform = platform;
        this.metricKey = metricKey;
        this.comparisonOperator = comparisonOperator;
        this.thresholdValue = thresholdValue;
        this.normalizedScore = normalizedScore;
    }

    public CodingPlatform getPlatform() {
        return platform;
    }

    public String getMetricKey() {
        return metricKey;
    }

    public String getComparisonOperator() {
        return comparisonOperator;
    }

    public BigDecimal getThresholdValue() {
        return thresholdValue;
    }

    public BigDecimal getNormalizedScore() {
        return normalizedScore;
    }
}

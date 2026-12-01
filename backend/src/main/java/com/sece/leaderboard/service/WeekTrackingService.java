package com.sece.leaderboard.service;

import com.sece.leaderboard.entity.*;
import com.sece.leaderboard.repository.*;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class WeekTrackingService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final TrackingWeekRepository trackingWeekRepository;
    private final WeeklyPlatformPerformanceRepository weeklyPerformanceRepository;
    private final ArchivedPlatformPerformanceRepository archivedPerformanceRepository;
    private final ArchivedAssessmentRepository archivedAssessmentRepository;
    private final PlatformScoreBandRepository scoreBandRepository;
    private final AssessmentRepository assessmentRepository;
    private final PlatformPerformanceRepository platformPerformanceRepository;
    private final JdbcTemplate jdbcTemplate;

    public WeekTrackingService(TrackingWeekRepository trackingWeekRepository,
                               WeeklyPlatformPerformanceRepository weeklyPerformanceRepository,
                               ArchivedPlatformPerformanceRepository archivedPerformanceRepository,
                               ArchivedAssessmentRepository archivedAssessmentRepository,
                               PlatformScoreBandRepository scoreBandRepository,
                               AssessmentRepository assessmentRepository,
                               PlatformPerformanceRepository platformPerformanceRepository,
                               JdbcTemplate jdbcTemplate) {
        this.trackingWeekRepository = trackingWeekRepository;
        this.weeklyPerformanceRepository = weeklyPerformanceRepository;
        this.archivedPerformanceRepository = archivedPerformanceRepository;
        this.archivedAssessmentRepository = archivedAssessmentRepository;
        this.scoreBandRepository = scoreBandRepository;
        this.assessmentRepository = assessmentRepository;
        this.platformPerformanceRepository = platformPerformanceRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public TrackingWeek beginWeek(LocalDate weekDate) {
        lockWeekWindow();
        String weekId = weekDate.toString();
        TrackingWeek existing = trackingWeekRepository.findById(weekId).orElse(null);
        if (existing != null) {
            if (!existing.isActive()) {
                throw new IllegalArgumentException("Week " + weekId + " has already been archived and cannot be replaced.");
            }
            return existing;
        }

        TrackingWeek latestActive = trackingWeekRepository.findTopByActiveTrueOrderByWeekDateDesc().orElse(null);
        if (latestActive != null && weekDate.isBefore(latestActive.getWeekDate())) {
            throw new IllegalArgumentException(
                    "New week " + weekId + " must not precede the latest active week " + latestActive.getWeekId() + "."
            );
        }

        TrackingWeek newWeek = trackingWeekRepository.saveAndFlush(new TrackingWeek(weekDate));
        List<TrackingWeek> activeWeeks = trackingWeekRepository.findByActiveTrueOrderByWeekDateAsc();
        while (activeWeeks.size() > 5) {
            archiveWeek(activeWeeks.get(0));
            activeWeeks = trackingWeekRepository.findByActiveTrueOrderByWeekDateAsc();
        }
        return newWeek;
    }

    @Transactional
    public boolean wouldArchiveOnBeginWeek(LocalDate weekDate) {
        if (weekDate == null) {
            throw new IllegalArgumentException("Week date is required");
        }
        lockWeekWindow();
        return !trackingWeekRepository.existsById(weekDate.toString())
                && trackingWeekRepository.countByActiveTrue() >= 5;
    }

    @Transactional(readOnly = true)
    public boolean hasExistingWeekPlatformData(LocalDate weekDate, Integer platformId) {
        if (weekDate == null || platformId == null) {
            return false;
        }
        String weekId = weekDate.toString();
        return weeklyPerformanceRepository.existsByTrackingWeekWeekIdAndPlatformId(weekId, platformId)
                || assessmentRepository.existsByTrackingWeekWeekIdAndPlatformId(weekId, platformId);
    }

    @Transactional
    public void replaceWeekData(TrackingWeek week, Collection<Integer> platformIds) {
        if (platformIds == null || platformIds.isEmpty()) {
            return;
        }
        weeklyPerformanceRepository.deleteByTrackingWeekWeekIdAndPlatformIdIn(week.getWeekId(), platformIds);
        assessmentRepository.deleteByTrackingWeekWeekIdAndPlatformIdIn(week.getWeekId(), platformIds);
        weeklyPerformanceRepository.flush();
        assessmentRepository.flush();
    }

    @Transactional(readOnly = true)
    public Map<WeeklyPerformanceKey, WeeklyPlatformPerformance> loadWeeklyPerformanceCache(
            TrackingWeek week, Collection<Integer> platformIds
    ) {
        Map<WeeklyPerformanceKey, WeeklyPlatformPerformance> cache = new HashMap<>();
        weeklyPerformanceRepository.findByTrackingWeekWeekIdAndPlatformIdIn(week.getWeekId(), platformIds)
                .forEach(row -> cache.put(keyFor(row), row));
        return cache;
    }

    @Transactional
    public void saveWeeklyPerformance(TrackingWeek week, Student student, CodingPlatform platform,
                                      PlatformPerformance performance) {
        Map<WeeklyPerformanceKey, WeeklyPlatformPerformance> cache =
                loadWeeklyPerformanceCache(week, List.of(platform.getId()));
        saveWeeklyPerformance(week, student, platform, performance, cache);
    }

    @Transactional
    public void saveWeeklyPerformance(TrackingWeek week, Student student, CodingPlatform platform,
                                     PlatformPerformance performance,
                                     Map<WeeklyPerformanceKey, WeeklyPlatformPerformance> cache) {
        BigDecimal normalizedScore = normalizeScore(platform, performance);
        WeeklyPerformanceKey key = new WeeklyPerformanceKey(student.getId(), platform.getId(), week.getWeekId());
        WeeklyPlatformPerformance weeklyPerformance = cache.get(key);
        if (weeklyPerformance == null) {
            weeklyPerformance = weeklyPerformanceRepository.save(
                    new WeeklyPlatformPerformance(student, platform, week, performance, normalizedScore)
            );
            cache.put(key, weeklyPerformance);
        } else {
            weeklyPerformance.updateFrom(performance, normalizedScore);
        }
    }

    @Transactional
    public void refreshCurrentPerformance() {
        refreshCurrentPerformance(true);
    }

    @Transactional
    public void refreshCurrentPerformance(boolean pruneDroppedPlatformRows) {
        List<Integer> platformIds = weeklyPerformanceRepository.findDistinctPlatformIds();
        if (platformIds.isEmpty()) {
            return;
        }

        TrackingWeek latestActive = trackingWeekRepository.findTopByActiveTrueOrderByWeekDateDesc().orElse(null);
        if (latestActive == null) {
            return;
        }

        List<WeeklyPlatformPerformance> latestRows =
                weeklyPerformanceRepository.findByTrackingWeekWeekIdAndPlatformIdIn(latestActive.getWeekId(), platformIds);
        Map<PlatformPerformanceKey, PlatformPerformance> currentByKey =
                new HashMap<>();
        platformPerformanceRepository.findByPlatformIdIn(platformIds).forEach(row ->
                currentByKey.put(new PlatformPerformanceKey(
                        row.getStudent().getId(), row.getPlatform().getId()), row)
        );
        java.util.Set<PlatformPerformanceKey> latestKeys = new java.util.HashSet<>();
        java.util.Set<Integer> platformsInLatestWeek = new java.util.HashSet<>();
        List<PlatformPerformance> currentRows = latestRows.stream()
                .map(weekly -> {
                    PlatformPerformanceKey key = new PlatformPerformanceKey(
                            weekly.getStudent().getId(), weekly.getPlatform().getId());
                    latestKeys.add(key);
                    platformsInLatestWeek.add(weekly.getPlatform().getId());
                    PlatformPerformance current = currentByKey.get(key);
                    if (current == null) {
                        current = new PlatformPerformance(weekly.getStudent(), weekly.getPlatform());
                    }
                    current.setProblemsSolved(weekly.getProblemsSolved());
                    current.setRating(weekly.getRating());
                    current.setAssessmentScore(weekly.getAssessmentScore());
                    current.setGlobalRank(weekly.getGlobalRank());
                    current.setAssessmentRank(weekly.getAssessmentRank());
                    current.setContestRating(weekly.getContestRating());
                    current.setUpdatedAt(weekly.getUpdatedAt());
                    return current;
                })
                .toList();
        platformPerformanceRepository.saveAll(currentRows);

        if (pruneDroppedPlatformRows && !platformsInLatestWeek.isEmpty()) {
            List<PlatformPerformance> staleRows = currentByKey.entrySet().stream()
                    .filter(entry -> platformsInLatestWeek.contains(entry.getKey().platformId())
                            && !latestKeys.contains(entry.getKey()))
                    .map(Map.Entry::getValue)
                    .toList();
            if (!staleRows.isEmpty()) {
                platformPerformanceRepository.deleteAllInBatch(staleRows);
            }
        }
    }

    private void archiveWeek(TrackingWeek week) {
        ZonedDateTime archivedAt = ZonedDateTime.now();
        List<WeeklyPlatformPerformance> performances =
                weeklyPerformanceRepository.findByTrackingWeekWeekId(week.getWeekId());
        archivedPerformanceRepository.saveAll(
                performances.stream().map(row -> new ArchivedPlatformPerformance(row, archivedAt)).toList()
        );
        weeklyPerformanceRepository.deleteAll(performances);

        List<Assessment> assessments = assessmentRepository.findByTrackingWeekWeekId(week.getWeekId());
        archivedAssessmentRepository.saveAll(
                assessments.stream().map(row -> new ArchivedAssessment(row, archivedAt)).toList()
        );
        assessmentRepository.deleteAll(assessments);

        week.setActive(false);
        week.setArchivedAt(archivedAt);
        trackingWeekRepository.save(week);
    }

    private void lockWeekWindow() {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            if ("PostgreSQL".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName())) {
                try (var statement = connection.createStatement()) {
                    statement.execute("SELECT pg_advisory_xact_lock(7816243901)");
                }
            }
            return null;
        });
    }

    public static void validateDigriMark(BigDecimal mark) {
        if (mark != null && (mark.compareTo(ZERO) < 0 || mark.compareTo(HUNDRED) > 0)) {
            throw new IllegalArgumentException("Digri assessment marks must be between 0 and 100.");
        }
    }

    private BigDecimal normalizeScore(CodingPlatform platform, PlatformPerformance performance) {
        String platformName = platform.getPlatformName().trim().toUpperCase();
        if (platformName.equals("DIGRI")) {
            BigDecimal mark = performance.getAssessmentScore();
            if (mark == null) {
                return null;
            }
            validateDigriMark(mark);
            return mark;
        }

        String metricKey;
        BigDecimal metricValue;
        if (platformName.equals("LEETCODE")) {
            if (performance.getGlobalRank() != null && performance.getGlobalRank() > 0) {
                metricKey = "global_rank";
                metricValue = BigDecimal.valueOf(performance.getGlobalRank());
            } else if (performance.getProblemsSolved() != null) {
                metricKey = "problems_solved";
                metricValue = BigDecimal.valueOf(performance.getProblemsSolved());
            } else {
                return null;
            }
        } else if (platformName.equals("SKILLRACK")) {
            if (performance.getGlobalRank() != null && performance.getGlobalRank() > 0) {
                metricKey = "global_rank";
                metricValue = BigDecimal.valueOf(performance.getGlobalRank());
            } else if (performance.getRating() != null) {
                metricKey = "points";
                metricValue = performance.getRating();
            } else {
                return null;
            }
        } else if (platformName.equals("CODEFORCES") || platformName.equals("ATCODER")) {
            if (performance.getGlobalRank() != null && performance.getGlobalRank() > 0) {
                metricKey = "global_rank";
                metricValue = BigDecimal.valueOf(performance.getGlobalRank());
            } else {
                BigDecimal rating = performance.getContestRating() != null && performance.getContestRating().compareTo(ZERO) > 0
                        ? performance.getContestRating()
                        : performance.getRating();
                if (rating != null && rating.compareTo(ZERO) > 0) {
                    metricKey = "contest_rating";
                    metricValue = rating;
                } else {
                    return null;
                }
            }
        } else {
            return null;
        }

        List<PlatformScoreBand> anchors = scoreBandRepository.findByPlatformIdAndMetricKeyOrderByThresholdValueAsc(
                        platform.getId(), metricKey
                );
        return interpolate(anchors, metricValue);
    }

    private BigDecimal interpolate(List<PlatformScoreBand> anchors, BigDecimal value) {
        if (anchors.isEmpty()) {
            return null;
        }

        PlatformScoreBand first = anchors.get(0);
        if (value.compareTo(first.getThresholdValue()) <= 0) {
            return first.getNormalizedScore().setScale(2, RoundingMode.HALF_UP);
        }

        for (int i = 1; i < anchors.size(); i++) {
            PlatformScoreBand lower = anchors.get(i - 1);
            PlatformScoreBand upper = anchors.get(i);
            if (value.compareTo(upper.getThresholdValue()) <= 0) {
                BigDecimal interval = upper.getThresholdValue().subtract(lower.getThresholdValue());
                BigDecimal scoreDelta = upper.getNormalizedScore().subtract(lower.getNormalizedScore());
                BigDecimal numerator = lower.getNormalizedScore().multiply(interval)
                        .add(value.subtract(lower.getThresholdValue()).multiply(scoreDelta));
                return numerator.divide(interval, 2, RoundingMode.HALF_UP);
            }
        }

        return anchors.get(anchors.size() - 1).getNormalizedScore().setScale(2, RoundingMode.HALF_UP);
    }

    private WeeklyPerformanceKey keyFor(WeeklyPlatformPerformance performance) {
        return new WeeklyPerformanceKey(
                performance.getStudent().getId(),
                performance.getPlatform().getId(),
                performance.getTrackingWeek().getWeekId()
        );
    }

    private record PlatformPerformanceKey(Long studentId, Integer platformId) {}

    public record WeeklyPerformanceKey(Long studentId, Integer platformId, String weekId) {}
}

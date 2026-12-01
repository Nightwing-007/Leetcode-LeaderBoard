package com.sece.leaderboard.service;

import com.sece.leaderboard.dto.LeaderboardRowDto;
import com.sece.leaderboard.entity.*;
import com.sece.leaderboard.repository.*;
import com.sece.leaderboard.repository.specification.RankSpecifications;
import com.sece.leaderboard.util.AcademicCohortUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

/**
 * High-performance Ranking Calculation Engine.
 * Eradicates all legacy hardcoded Java composite scores by delegating min-max normalization,
 * weighting, and window ranking directly to optimized PostgreSQL views.
 */
@Service
@Transactional(readOnly = true)
public class LeaderboardService {

    private final RankCollegeTopperRepository rankCollegeTopperRepository;
    private final RankYearTopperRepository rankYearTopperRepository;
    private final RankDepartmentTopperRepository rankDepartmentTopperRepository;
    private final RankDepartmentYearTopperRepository rankDepartmentYearTopperRepository;
    private final RankClassTopperRepository rankClassTopperRepository;
    private final StudentOverallScoreRepository studentOverallScoreRepository;
    private final StudentRepository studentRepository;
    private final PlatformPerformanceRepository platformPerformanceRepository;
    private final PlatformAccountRepository platformAccountRepository;
    private final AssessmentRepository assessmentRepository;
    private final TrackingWeekRepository trackingWeekRepository;
    private final WeeklyPlatformPerformanceRepository weeklyPerformanceRepository;

    public LeaderboardService(
            RankCollegeTopperRepository rankCollegeTopperRepository,
            RankYearTopperRepository rankYearTopperRepository,
            RankDepartmentTopperRepository rankDepartmentTopperRepository,
            RankDepartmentYearTopperRepository rankDepartmentYearTopperRepository,
            RankClassTopperRepository rankClassTopperRepository,
            StudentOverallScoreRepository studentOverallScoreRepository,
            StudentRepository studentRepository,
            PlatformPerformanceRepository platformPerformanceRepository,
            PlatformAccountRepository platformAccountRepository,
            AssessmentRepository assessmentRepository
    ) {
        this(
                rankCollegeTopperRepository,
                rankYearTopperRepository,
                rankDepartmentTopperRepository,
                rankDepartmentYearTopperRepository,
                rankClassTopperRepository,
                studentOverallScoreRepository,
                studentRepository,
                platformPerformanceRepository,
                platformAccountRepository,
                assessmentRepository,
                null,
                null
        );
    }

    @Autowired
    public LeaderboardService(
            RankCollegeTopperRepository rankCollegeTopperRepository,
            RankYearTopperRepository rankYearTopperRepository,
            RankDepartmentTopperRepository rankDepartmentTopperRepository,
            RankDepartmentYearTopperRepository rankDepartmentYearTopperRepository,
            RankClassTopperRepository rankClassTopperRepository,
            StudentOverallScoreRepository studentOverallScoreRepository,
            StudentRepository studentRepository,
            PlatformPerformanceRepository platformPerformanceRepository,
            PlatformAccountRepository platformAccountRepository,
            AssessmentRepository assessmentRepository,
            TrackingWeekRepository trackingWeekRepository,
            WeeklyPlatformPerformanceRepository weeklyPerformanceRepository
    ) {
        this.rankCollegeTopperRepository = rankCollegeTopperRepository;
        this.rankYearTopperRepository = rankYearTopperRepository;
        this.rankDepartmentTopperRepository = rankDepartmentTopperRepository;
        this.rankDepartmentYearTopperRepository = rankDepartmentYearTopperRepository;
        this.rankClassTopperRepository = rankClassTopperRepository;
        this.studentOverallScoreRepository = studentOverallScoreRepository;
        this.studentRepository = studentRepository;
        this.platformPerformanceRepository = platformPerformanceRepository;
        this.platformAccountRepository = platformAccountRepository;
        this.assessmentRepository = assessmentRepository;
        this.trackingWeekRepository = trackingWeekRepository;
        this.weeklyPerformanceRepository = weeklyPerformanceRepository;
    }

    // =========================================================================
    // 1. Paginated View-Engine Methods (v_rank_* and v_student_overall_scores)
    // =========================================================================

    public static Sort deterministicRankSort() {
        return Sort.by(
                Sort.Order.asc("rank"),
                Sort.Order.desc("overallScore").nullsLast(),
                Sort.Order.asc("lcGlobalRank").nullsLast(),
                Sort.Order.desc("srPoints").nullsLast(),
                Sort.Order.asc("registerNumber")
        );
    }

    private static Sort topperSort(String sortBy, boolean yearDescendingOrder) {
        if ("score".equalsIgnoreCase(sortBy) || "overall_score".equalsIgnoreCase(sortBy)) {
            if (yearDescendingOrder) {
                return Sort.by(
                        Sort.Order.desc("overallScore").nullsLast(),
                        Sort.Order.asc("rank"),
                        Sort.Order.desc("academicYear"),
                        Sort.Order.asc("lcGlobalRank").nullsLast(),
                        Sort.Order.desc("srPoints").nullsLast(),
                        Sort.Order.asc("registerNumber")
                );
            }
            return Sort.by(
                    Sort.Order.desc("overallScore").nullsLast(),
                    Sort.Order.asc("rank"),
                    Sort.Order.asc("lcGlobalRank").nullsLast(),
                    Sort.Order.desc("srPoints").nullsLast(),
                    Sort.Order.asc("registerNumber")
            );
        }
        return yearDescendingOrder ? departmentYearRankSort() : deterministicRankSort();
    }

    private Pageable withDeterministicRankOrder(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), deterministicRankSort());
    }

    private Pageable withTopperSort(Pageable pageable, String sortBy, boolean departmentYearOrder) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), topperSort(sortBy, departmentYearOrder));
    }

    private boolean hasConflictingYearAndBatch(Integer academicYear, String batch) {
        if (academicYear == null || batch == null || batch.isBlank() || "All".equalsIgnoreCase(batch)) {
            return false;
        }
        Integer batchYear = inferAcademicYearFromBatch(batch);
        return batchYear != null && !academicYear.equals(batchYear);
    }

    private Integer resolveEffectiveAcademicYear(Integer academicYear, String batch) {
        return academicYear != null ? academicYear : inferAcademicYearFromBatch(batch);
    }

    public Page<LeaderboardRowDto> getCollegeToppers(Pageable pageable) {
        return rankCollegeTopperRepository.findAll(withDeterministicRankOrder(pageable))
                .map(this::mapRankRecordToRowDto);
    }

    public Page<LeaderboardRowDto> getCollegeToppers(String dept, Integer academicYear, String query, Pageable pageable) {
        return getCollegeToppers(dept, academicYear, "All", "All", "All", query, "rank", pageable);
    }

    public Page<LeaderboardRowDto> getCollegeToppers(
            String dept, Integer academicYear, String batch, String section, String gender,
            String query, String sortBy, Pageable pageable
    ) {
        Pageable sorted = withTopperSort(pageable, sortBy, false);
        if (hasConflictingYearAndBatch(academicYear, batch)) {
            return Page.empty(sorted);
        }
        return rankCollegeTopperRepository.findAll(
                RankSpecifications.filter(dept, resolveEffectiveAcademicYear(academicYear, batch), section, query, gender),
                sorted
        ).map(this::mapRankRecordToRowDto);
    }

    public Page<LeaderboardRowDto> getYearToppers(Integer academicYear, Pageable pageable) {
        return rankYearTopperRepository.findByAcademicYear(
                academicYear,
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), departmentYearRankSort())
        ).map(this::mapRankRecordToRowDto);
    }

    public Page<LeaderboardRowDto> getYearToppers(Integer academicYear, String dept, String query, Pageable pageable) {
        return getYearToppers(academicYear, dept, "All", "All", "All", query, "rank", pageable);
    }

    public Page<LeaderboardRowDto> getYearToppers(
            Integer academicYear, String dept, String batch, String section, String gender,
            String query, String sortBy, Pageable pageable
    ) {
        Pageable sorted = withTopperSort(pageable, sortBy, true);
        if (hasConflictingYearAndBatch(academicYear, batch)) {
            return Page.empty(sorted);
        }
        return rankYearTopperRepository.findAll(
                RankSpecifications.filter(dept, resolveEffectiveAcademicYear(academicYear, batch), section, query, gender),
                sorted
        ).map(this::mapRankRecordToRowDto);
    }

    public Page<LeaderboardRowDto> getDepartmentToppers(String department, Pageable pageable) {
        return rankDepartmentTopperRepository.findByDepartmentIgnoreCase(
                        department, withDeterministicRankOrder(pageable))
                .map(this::mapRankRecordToRowDto);
    }

    public Page<LeaderboardRowDto> getDepartmentToppers(String department, Integer academicYear, String query, Pageable pageable) {
        return getDepartmentToppers(department, academicYear, "All", "All", "All", query, "rank", pageable);
    }

    public Page<LeaderboardRowDto> getDepartmentToppers(
            String department, Integer academicYear, String batch, String section, String gender,
            String query, String sortBy, Pageable pageable
    ) {
        Pageable sorted = withTopperSort(pageable, sortBy, false);
        if (hasConflictingYearAndBatch(academicYear, batch)) {
            return Page.empty(sorted);
        }
        return rankDepartmentTopperRepository.findAll(
                RankSpecifications.filter(department, resolveEffectiveAcademicYear(academicYear, batch), section, query, gender),
                sorted
        ).map(this::mapRankRecordToRowDto);
    }

    public Page<LeaderboardRowDto> getDepartmentYearToppers(String department, Integer academicYear, Pageable pageable) {
        return getDepartmentYearToppers(department, academicYear, null, pageable);
    }

    public Page<LeaderboardRowDto> getDepartmentYearToppers(String department, Integer academicYear, String query, Pageable pageable) {
        return getDepartmentYearToppers(department, academicYear, "All", "All", "All", query, "rank", pageable);
    }

    public Page<LeaderboardRowDto> getDepartmentYearToppers(
            String department, Integer academicYear, String batch, String section, String gender,
            String query, String sortBy, Pageable pageable
    ) {
        Pageable sorted = withTopperSort(pageable, sortBy, true);
        if (hasConflictingYearAndBatch(academicYear, batch)) {
            return Page.empty(sorted);
        }
        return rankDepartmentYearTopperRepository.findAll(
                RankSpecifications.filter(department, resolveEffectiveAcademicYear(academicYear, batch), section, query, gender),
                sorted
        ).map(this::mapRankRecordToRowDto);
    }

    private static Sort departmentYearRankSort() {
        return Sort.by(
                Sort.Order.asc("rank"),
                Sort.Order.desc("academicYear"),
                Sort.Order.desc("overallScore").nullsLast(),
                Sort.Order.asc("lcGlobalRank").nullsLast(),
                Sort.Order.desc("srPoints").nullsLast(),
                Sort.Order.asc("registerNumber")
        );
    }

    public Page<LeaderboardRowDto> getClassToppers(String department, Integer academicYear, String section, Pageable pageable) {
        return rankClassTopperRepository.findByDepartmentIgnoreCaseAndAcademicYearAndSectionIgnoreCase(
                department, academicYear, section, withDeterministicRankOrder(pageable)
        ).map(this::mapRankRecordToRowDto);
    }

    public Page<LeaderboardRowDto> getClassToppers(String department, Integer academicYear, String section, String query, Pageable pageable) {
        return rankClassTopperRepository.findAll(
                RankSpecifications.filter(department, academicYear, section, query),
                withDeterministicRankOrder(pageable)
        ).map(this::mapRankRecordToRowDto);
    }

    public Page<LeaderboardRowDto> getOverallScores(Pageable pageable) {
        return studentOverallScoreRepository.findAll(pageable)
                .map(this::mapOverallScoreToRowDto);
    }

    // =========================================================================
    // 2. Podium (Top 3 Performers)
    // =========================================================================

    public List<LeaderboardRowDto> getPodium(String viewType, String dept, String batch) {
        return getPodium(viewType, dept, batch, "All");
    }

    public List<LeaderboardRowDto> getPodium(String viewType, String dept, String batch, String gender) {
        List<LeaderboardRowDto> full = getLeaderboard(viewType, dept, batch, gender, "", "rank");
        return full.stream().limit(3).collect(Collectors.toList());
    }

    // =========================================================================
    // 3. Multi-Tab Leaderboard Retrieval (Zero Hardcoded Java Math)
    // =========================================================================

    public List<LeaderboardRowDto> getLeaderboard(
            String viewType,
            String dept,
            String batch,
            String gender,
            String query,
            String sortBy
    ) {
        return getLeaderboard(
                viewType, dept, inferAcademicYearFromBatch(batch), "All", batch, gender, query, sortBy
        );
    }

    public List<LeaderboardRowDto> getLeaderboard(
            String viewType,
            String dept,
            Integer academicYear,
            String section,
            String batch,
            String gender,
            String query,
            String sortBy
    ) {

        // A. Overall Tab: Delegated directly to PostgreSQL dynamic ranking views
        if ("overall".equalsIgnoreCase(viewType)) {
            Pageable pageable = PageRequest.of(0, 10000, deterministicRankSort());
            Pageable yearPageable = PageRequest.of(0, 10000, departmentYearRankSort());
            List<? extends LeaderboardRankRecord> rankedStudents;
            if (dept != null && !"All".equalsIgnoreCase(dept) && academicYear != null) {
                rankedStudents = rankDepartmentYearTopperRepository.findAll(
                        RankSpecifications.filter(dept, academicYear, section, query, gender), yearPageable
                ).getContent();
            } else if (dept != null && !"All".equalsIgnoreCase(dept)) {
                rankedStudents = rankDepartmentTopperRepository.findAll(
                        RankSpecifications.filter(dept, null, section, query, gender), pageable
                ).getContent();
            } else if (academicYear != null) {
                rankedStudents = rankYearTopperRepository.findAll(
                        RankSpecifications.filter(null, academicYear, section, query, gender), yearPageable
                ).getContent();
            } else {
                rankedStudents = rankCollegeTopperRepository.findAll(
                        RankSpecifications.filter(null, null, section, query, gender), pageable
                ).getContent();
            }
            return mapRankRecordsToRowDtos(rankedStudents);
        }

        return getPlatformLeaderboardRows(viewType, dept, academicYear, section, batch, gender, query, sortBy);
    }

    public Page<LeaderboardRowDto> getLeaderboardPage(
            String viewType,
            String department,
            Integer academicYear,
            String section,
            String batch,
            String gender,
            String query,
            String sortBy,
            Pageable pageable
    ) {
        List<LeaderboardRowDto> rankedRows = getPlatformLeaderboardRows(
                viewType, department, academicYear, section, batch, gender, query, sortBy
        );
        int start = (int) Math.min(pageable.getOffset(), rankedRows.size());
        int end = Math.min(start + pageable.getPageSize(), rankedRows.size());
        List<LeaderboardRowDto> content = new ArrayList<>(rankedRows.subList(start, end));
        for (int index = 0; index < content.size(); index++) {
            content.get(index).setRank(start + index + 1L);
        }
        return new PageImpl<>(content, pageable, rankedRows.size());
    }

    private List<LeaderboardRowDto> getPlatformLeaderboardRows(
            String viewType,
            String dept,
            Integer academicYear,
            String section,
            String batch,
            String gender,
            String query,
            String sortBy
    ) {
        List<Student> students = studentRepository.findAll().stream()
                .filter(student -> matchesFilter(student.getDepartment(), dept))
                .filter(student -> academicYear == null || academicYear.equals(student.getAcademicYear()))
                .filter(student -> matchesFilter(student.getSection(), section))
                .filter(student -> matchesFilter(student.getBatch(), batch))
                .filter(student -> matchesFilter(student.getGender(), gender))
                .toList();

        List<Long> studentIds = students.stream().map(Student::getId).toList();
        PlatformMetricContext metricContext = loadPlatformMetricContext(studentIds);
        Map<Long, StudentOverallScore> overallScores = studentOverallScoreRepository.findAllById(studentIds)
                .stream()
                .collect(Collectors.toMap(StudentOverallScore::getStudentId, score -> score));
        List<LeaderboardRowDto> rows = students.stream()
                .map(student -> mapStudentToRowDto(student, overallScores.get(student.getId()), metricContext))
                .collect(Collectors.toList());

        // Sort based on requested platform metric
        Comparator<LeaderboardRowDto> comparator = getPlatformComparator(viewType, sortBy);
        if (query != null && !query.isBlank()) {
            String normalizedQuery = query.trim().toLowerCase();
            rows = rows.stream().filter(student ->
                    (student.getName() != null && student.getName().toLowerCase().contains(normalizedQuery))
                    || (student.getRollNo() != null && student.getRollNo().toLowerCase().contains(normalizedQuery))
                    || (student.getLeetcodeId() != null && student.getLeetcodeId().toLowerCase().contains(normalizedQuery))
            ).collect(Collectors.toList());
        }
        rows.sort(comparator.thenComparing(
                LeaderboardRowDto::getRollNo,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)
        ));
        for (int index = 0; index < rows.size(); index++) {
            rows.get(index).setRank(index + 1L);
        }
        return rows;
    }

    private boolean matchesFilter(String value, String filter) {
        return filter == null || filter.isBlank() || "All".equalsIgnoreCase(filter)
                || (value != null && value.equalsIgnoreCase(filter));
    }

    private Comparator<LeaderboardRowDto> getPlatformComparator(String viewType, String sortBy) {
        if ("leetcode".equalsIgnoreCase(viewType)) {
            if ("solved".equalsIgnoreCase(sortBy) || "lc_solved".equalsIgnoreCase(sortBy)) {
                return (a, b) -> comparePositiveMetrics(a.getLcSolvedTotal(), b.getLcSolvedTotal(), false);
            }
            if ("rating".equalsIgnoreCase(sortBy) || "lc_rating".equalsIgnoreCase(sortBy)) {
                return (a, b) -> comparePositiveMetrics(a.getLcContestRating(), b.getLcContestRating(), false);
            }
            if ("contests".equalsIgnoreCase(sortBy) || "lc_contests".equalsIgnoreCase(sortBy)) {
                return (a, b) -> comparePositiveMetrics(a.getLcContestsAttended(), b.getLcContestsAttended(), false);
            }
            // Default: global rank ASC, unranked students (> 0 check) sort to the bottom
            return (a, b) -> {
                Long rA = (a.getLcGlobalRank() != null && a.getLcGlobalRank() > 0) ? a.getLcGlobalRank() : Long.MAX_VALUE;
                Long rB = (b.getLcGlobalRank() != null && b.getLcGlobalRank() > 0) ? b.getLcGlobalRank() : Long.MAX_VALUE;
                int cmp = rA.compareTo(rB);
                if (cmp != 0) return cmp;
                BigDecimal ratingA = a.getLcContestRating() != null ? a.getLcContestRating() : BigDecimal.ZERO;
                BigDecimal ratingB = b.getLcContestRating() != null ? b.getLcContestRating() : BigDecimal.ZERO;
                int rCmp = ratingB.compareTo(ratingA);
                if (rCmp != 0) return rCmp;
                Integer sA = a.getLcSolvedTotal() != null ? a.getLcSolvedTotal() : 0;
                Integer sB = b.getLcSolvedTotal() != null ? b.getLcSolvedTotal() : 0;
                return sB.compareTo(sA);
            };
        }

        if ("pgp".equalsIgnoreCase(viewType)) {
            if ("solved".equalsIgnoreCase(sortBy) || "pgp_solved".equalsIgnoreCase(sortBy)) {
                return (a, b) -> comparePositiveMetrics(a.getPgpProgramsSolved(), b.getPgpProgramsSolved(), false);
            }
            if ("pgp_rank".equalsIgnoreCase(sortBy)) {
                return (a, b) -> {
                    Long rA = (a.getPgpSkillrackRank() != null && a.getPgpSkillrackRank() > 0) ? a.getPgpSkillrackRank() : Long.MAX_VALUE;
                    Long rB = (b.getPgpSkillrackRank() != null && b.getPgpSkillrackRank() > 0) ? b.getPgpSkillrackRank() : Long.MAX_VALUE;
                    int cmp = rA.compareTo(rB);
                    if (cmp != 0) return cmp;
                    Integer pA = a.getPgpPoints() != null ? a.getPgpPoints() : 0;
                    Integer pB = b.getPgpPoints() != null ? b.getPgpPoints() : 0;
                    return pB.compareTo(pA);
                };
            }
            // Default: points DESC
            return (a, b) -> comparePositiveMetrics(a.getPgpPoints(), b.getPgpPoints(), false);
        }

        if ("weekly".equalsIgnoreCase(viewType)) {
            if ("weekly_code".equalsIgnoreCase(sortBy)) {
                return (a, b) -> comparePositiveMetrics(a.getWeeklyCodeScore(), b.getWeeklyCodeScore(), false);
            }
            if ("weekly_mcq".equalsIgnoreCase(sortBy)) {
                return (a, b) -> comparePositiveMetrics(a.getWeeklyMcqScore(), b.getWeeklyMcqScore(), false);
            }
            if ("weekly_rank".equalsIgnoreCase(sortBy)) {
                return (a, b) -> {
                    Integer rA = (a.getWeeklyRank() != null && a.getWeeklyRank() > 0) ? a.getWeeklyRank() : Integer.MAX_VALUE;
                    Integer rB = (b.getWeeklyRank() != null && b.getWeeklyRank() > 0) ? b.getWeeklyRank() : Integer.MAX_VALUE;
                    int cmp = rA.compareTo(rB);
                    if (cmp != 0) return cmp;
                    Integer sA = a.getWeeklyScore() != null ? a.getWeeklyScore() : 0;
                    Integer sB = b.getWeeklyScore() != null ? b.getWeeklyScore() : 0;
                    return sB.compareTo(sA);
                };
            }
            return (a, b) -> comparePositiveMetrics(a.getWeeklyScore(), b.getWeeklyScore(), false);
        }

        return Comparator.comparing(LeaderboardRowDto::getOverallScore, Comparator.nullsLast(Comparator.reverseOrder()));
    }

    private static int comparePositiveMetrics(Number left, Number right, boolean ascending) {
        boolean hasLeft = left != null && left.doubleValue() > 0;
        boolean hasRight = right != null && right.doubleValue() > 0;
        if (!hasLeft && !hasRight) return 0;
        if (!hasLeft) return 1;
        if (!hasRight) return -1;
        int comparison = Double.compare(left.doubleValue(), right.doubleValue());
        return ascending ? comparison : -comparison;
    }

    // =========================================================================
    // 4. Clean Entity -> DTO Mappers
    // =========================================================================

    private LeaderboardRowDto mapRankRecordToRowDto(LeaderboardRankRecord record) {
        return mapRankRecordToRowDto(record, loadPlatformMetricContext(List.of(record.getStudentId())));
    }

    private List<LeaderboardRowDto> mapRankRecordsToRowDtos(List<? extends LeaderboardRankRecord> records) {
        List<Long> studentIds = records.stream().map(LeaderboardRankRecord::getStudentId).toList();
        PlatformMetricContext metricContext = loadPlatformMetricContext(studentIds);
        return records.stream()
                .map(record -> mapRankRecordToRowDto(record, metricContext))
                .toList();
    }

    private LeaderboardRowDto mapRankRecordToRowDto(
            LeaderboardRankRecord record,
            PlatformMetricContext metricContext
    ) {
        LeaderboardRowDto dto = new LeaderboardRowDto();
        dto.setId(record.getStudentId());
        dto.setRank(record.getRank());
        dto.setRollNo(record.getRegisterNumber());
        dto.setName(record.getName());
        dto.setDepartment(record.getDepartment());
        dto.setAcademicYear(record.getAcademicYear());
        dto.setBatch(inferBatchFromAcademicYear(record.getAcademicYear()));
        dto.setSection(record.getSection());
        dto.setGender(record.getGender());

        // Strictly pre-calculated overall score from PostgreSQL view
        dto.setOverallScore(record.getOverallScore());
        dto.setCompositeScore(record.getOverallScore() != null ? record.getOverallScore().longValue() : null);
        dto.setCategory(record.getCategory());
        dto.setSrGlobalRank(record.getSrGlobalRank());

        if (record instanceof RankClassTopper classTopper) {
            dto.setClassSize(classTopper.getClassSize());
            dto.setPercentile(classTopper.getPercentile());
        }

        attachStudentPlatformMetrics(dto, record.getStudentId(), metricContext);
        return dto;
    }

    private LeaderboardRowDto mapOverallScoreToRowDto(StudentOverallScore score) {
        LeaderboardRowDto dto = new LeaderboardRowDto();
        dto.setId(score.getStudentId());
        dto.setRollNo(score.getRegisterNumber());
        dto.setName(score.getName());
        dto.setDepartment(score.getDepartment());
        dto.setAcademicYear(score.getAcademicYear());
        dto.setBatch(inferBatchFromAcademicYear(score.getAcademicYear()));
        dto.setSection(score.getSection());
        dto.setGender(score.getGender());
        dto.setOverallScore(score.getOverallScore());
        dto.setCompositeScore(score.getOverallScore() != null ? score.getOverallScore().longValue() : null);
        dto.setCategory(score.getCategory());
        dto.setSrGlobalRank(score.getSrGlobalRank());

        attachStudentPlatformMetrics(dto, score.getStudentId());
        return dto;
    }

    private LeaderboardRowDto mapStudentToRowDto(
            Student s,
            StudentOverallScore score,
            PlatformMetricContext metricContext
    ) {
        LeaderboardRowDto dto = new LeaderboardRowDto();
        dto.setId(s.getId());
        dto.setRollNo(s.getRegisterNumber());
        dto.setName(s.getName());
        dto.setDepartment(s.getDepartment());
        dto.setBatch(s.getBatch());
        dto.setSection(s.getSection());
        dto.setAcademicYear(s.getAcademicYear());
        dto.setGender(s.getGender());

        if (score != null) {
            dto.setOverallScore(score.getOverallScore());
            dto.setCompositeScore(score.getOverallScore() != null ? score.getOverallScore().longValue() : null);
            dto.setCategory(score.getCategory());
        }

        attachStudentPlatformMetrics(dto, s.getId(), metricContext);
        dto.setSrGlobalRank(dto.getPgpSkillrackRank());
        return dto;
    }

    private void attachStudentPlatformMetrics(LeaderboardRowDto dto, Long studentId) {
        if (studentId == null) return;
        attachStudentPlatformMetrics(dto, studentId, loadPlatformMetricContext(List.of(studentId)));
    }

    private void attachStudentPlatformMetrics(
            LeaderboardRowDto dto,
            Long studentId,
            PlatformMetricContext metricContext
    ) {
        if (studentId == null) return;

        List<PlatformPerformance> perfList = metricContext.performanceByStudent()
                .getOrDefault(studentId, List.of());
        Map<Integer, BigDecimal> normalizedByPlatform = metricContext.normalizedByStudent()
                .getOrDefault(studentId, Map.of());
        Integer digriPerfRank = null;
        for (PlatformPerformance perf : perfList) {
            if (perf.getCodingPlatform() == null) continue;
            Integer platformId = perf.getCodingPlatform().getId();
            String platform = perf.getCodingPlatform().getPlatformName();
            PlatformAccount account = metricContext.accountsByStudent()
                    .getOrDefault(studentId, Map.of())
                    .get(platformId);

            if ("LeetCode".equalsIgnoreCase(platform)) {
                dto.setLcSolvedTotal(perf.getProblemsSolved());
                dto.setLcContestRating(perf.getContestRating() != null ? perf.getContestRating() : perf.getRating());
                dto.setLcGlobalRank(perf.getGlobalRank());
                dto.setLcNormalizedScore(normalizedByPlatform.get(platformId));
                if (account != null) dto.setLeetcodeId(account.getPlatformUsername());
            } else if ("SkillRack".equalsIgnoreCase(platform)) {
                dto.setPgpProgramsSolved(perf.getProblemsSolved());
                if (perf.getRating() != null) dto.setPgpPoints(perf.getRating().intValue());
                dto.setPgpSkillrackRank(perf.getGlobalRank());
                dto.setSrNormalizedScore(normalizedByPlatform.get(platformId));
            } else if ("Codeforces".equalsIgnoreCase(platform)) {
                dto.setCodeforcesSolved(perf.getProblemsSolved());
                dto.setCodeforcesRating(perf.getContestRating() != null ? perf.getContestRating() : perf.getRating());
                dto.setCodeforcesRank(perf.getGlobalRank());
                if (account != null) dto.setCodeforcesId(account.getPlatformUsername());
            } else if ("AtCoder".equalsIgnoreCase(platform)) {
                dto.setAtcoderSolved(perf.getProblemsSolved());
                dto.setAtcoderRating(perf.getContestRating() != null ? perf.getContestRating() : perf.getRating());
                dto.setAtcoderRank(perf.getGlobalRank());
                if (account != null) dto.setAtcoderId(account.getPlatformUsername());
            } else if ("Digri".equalsIgnoreCase(platform)) {
                dto.setDigriSolved(perf.getProblemsSolved());
                if (account != null) dto.setDigriId(account.getPlatformUsername());
                if (!metricContext.hasActiveDigri() && perf.getAssessmentScore() != null) {
                    dto.setDigriScore(perf.getAssessmentScore());
                }
                if (perf.getAssessmentRank() != null) {
                    digriPerfRank = perf.getAssessmentRank().intValue();
                }
            } else if (!metricContext.hasActiveDigri()
                    && ("Weekly".equalsIgnoreCase(platform) || "Weekly Assessment".equalsIgnoreCase(platform))) {
                if (perf.getRating() != null) dto.setWeeklyCodeScore(perf.getRating().intValue());
                if (perf.getAssessmentScore() != null) dto.setWeeklyScore(perf.getAssessmentScore().intValue());
                if (perf.getAssessmentRank() != null) dto.setWeeklyRank(perf.getAssessmentRank().intValue());
            }
        }

        if (metricContext.hasActiveDigri()) {
            DigriWeeklySummary summary = metricContext.activeDigriByStudent().get(studentId);
            if (summary != null) {
                dto.setDigriScore(summary.exactAverageScore());
                dto.setWeeklyScore(summary.averageScore());
                dto.setWeeklyCodeScore(summary.latestCodeScore());
                dto.setWeeklyMcqScore(summary.latestMcqScore());
                dto.setWeeklyRank(summary.latestRank() != null ? summary.latestRank() : digriPerfRank);
                dto.setWeeklyTestName(summary.latestTestName());
            }
            return;
        }

        // Legacy fallback when no active-week Digri assessments exist yet
        Assessment assessment = metricContext.latestAssessmentByStudent().get(studentId);
        if (assessment != null) {
            if (assessment.getScore() != null) {
                dto.setWeeklyScore(assessment.getScore().intValue());
                if (dto.getDigriScore() == null) {
                    dto.setDigriScore(assessment.getScore());
                }
            }
            if (assessment.getRating() != null) dto.setWeeklyCodeScore(assessment.getRating().intValue());
            if (assessment.getMcqScore() != null) dto.setWeeklyMcqScore(assessment.getMcqScore().intValue());
            if (assessment.getRank() != null) dto.setWeeklyRank(assessment.getRank().intValue());
            dto.setWeeklyTestName(assessment.getAssessmentName());
        }
    }

    private PlatformMetricContext loadPlatformMetricContext(Collection<Long> studentIds) {
        if (studentIds.isEmpty()) {
            return new PlatformMetricContext(Map.of(), Map.of(), Map.of(), false, Map.of(), Map.of());
        }

        Map<Long, List<PlatformPerformance>> performances = platformPerformanceRepository
                .findByStudentIdIn(studentIds)
                .stream()
                .collect(Collectors.groupingBy(performance -> performance.getStudent().getId()));
        Map<Long, Map<Integer, PlatformAccount>> accounts = platformAccountRepository
                .findByStudentIdIn(studentIds)
                .stream()
                .collect(Collectors.groupingBy(
                        account -> account.getStudent().getId(),
                        Collectors.toMap(account -> account.getPlatform().getId(), account -> account)
                ));

        Map<Long, Map<Integer, BigDecimal>> normalizedByStudent = new HashMap<>();
        if (trackingWeekRepository != null && weeklyPerformanceRepository != null) {
            trackingWeekRepository.findTopByActiveTrueOrderByWeekDateDesc().ifPresent(latestWeek -> {
                List<Integer> platformIds = weeklyPerformanceRepository.findDistinctPlatformIds();
                if (!platformIds.isEmpty()) {
                    weeklyPerformanceRepository
                            .findByTrackingWeekWeekIdAndPlatformIdIn(latestWeek.getWeekId(), platformIds)
                            .forEach(row -> {
                                if (row.getNormalizedScore() != null && row.getStudent() != null && row.getPlatform() != null) {
                                    normalizedByStudent
                                            .computeIfAbsent(row.getStudent().getId(), ignored -> new HashMap<>())
                                            .put(row.getPlatform().getId(), row.getNormalizedScore());
                                }
                            });
                }
            });
        }

        boolean hasActiveDigri = assessmentRepository
                .existsByTrackingWeekActiveTrueAndPlatformPlatformNameIgnoreCase("Digri");
        if (hasActiveDigri) {
            Map<Long, List<Assessment>> grouped = assessmentRepository
                    .findByStudentIdInAndTrackingWeekActiveTrueAndPlatformPlatformNameIgnoreCaseOrderByTrackingWeekWeekDateDescIdDesc(
                            studentIds, "Digri"
                    )
                    .stream()
                    .filter(a -> a.getScore() != null)
                    .collect(Collectors.groupingBy(a -> a.getStudent().getId()));
            Map<Long, DigriWeeklySummary> activeDigriByStudent = new HashMap<>();
            grouped.forEach((id, list) -> {
                BigDecimal sum = list.stream()
                        .map(Assessment::getScore)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal exactAvg = sum.divide(BigDecimal.valueOf(list.size()), 2, RoundingMode.HALF_UP);
                int avg = sum.divide(BigDecimal.valueOf(list.size()), 0, RoundingMode.HALF_UP).intValue();
                Assessment latest = list.get(0);
                activeDigriByStudent.put(id, new DigriWeeklySummary(
                        exactAvg,
                        avg,
                        latest.getRating() != null ? latest.getRating().intValue() : null,
                        latest.getMcqScore() != null ? latest.getMcqScore().intValue() : null,
                        latest.getRank() != null ? latest.getRank().intValue() : null,
                        latest.getAssessmentName()
                ));
            });
            return new PlatformMetricContext(performances, accounts, normalizedByStudent, true, activeDigriByStudent, Map.of());
        }

        Map<Long, Assessment> latestAssessments = new HashMap<>();
        for (Assessment assessment : assessmentRepository
                .findByStudentIdInOrderByAssessmentDateDescIdDesc(studentIds)) {
            latestAssessments.putIfAbsent(assessment.getStudent().getId(), assessment);
        }
        return new PlatformMetricContext(performances, accounts, normalizedByStudent, false, Map.of(), latestAssessments);
    }

    private record DigriWeeklySummary(
            BigDecimal exactAverageScore,
            Integer averageScore,
            Integer latestCodeScore,
            Integer latestMcqScore,
            Integer latestRank,
            String latestTestName
    ) {}

    private record PlatformMetricContext(
            Map<Long, List<PlatformPerformance>> performanceByStudent,
            Map<Long, Map<Integer, PlatformAccount>> accountsByStudent,
            Map<Long, Map<Integer, BigDecimal>> normalizedByStudent,
            boolean hasActiveDigri,
            Map<Long, DigriWeeklySummary> activeDigriByStudent,
            Map<Long, Assessment> latestAssessmentByStudent
    ) {}

    // =========================================================================
    // 5. Utility Helpers
    // =========================================================================

    public static String inferBatchFromAcademicYear(Integer academicYear) {
        return AcademicCohortUtils.inferBatchFromAcademicYear(academicYear);
    }

    public static Integer inferAcademicYearFromBatch(String batch) {
        return AcademicCohortUtils.inferAcademicYearFromBatch(batch);
    }
}

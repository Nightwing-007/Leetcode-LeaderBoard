package com.sece.leaderboard.ingestion;

import com.sece.leaderboard.dto.BatchUploadResponseDto;
import com.sece.leaderboard.dto.LeaderboardRowDto;
import com.sece.leaderboard.entity.CodingPlatform;
import com.sece.leaderboard.entity.PlatformScoreBand;
import com.sece.leaderboard.leaderboard.LeaderboardApplication;
import com.sece.leaderboard.repository.*;
import com.sece.leaderboard.service.ExcelDatabaseSeeder;
import com.sece.leaderboard.service.ExcelImportService;
import com.sece.leaderboard.service.LeaderboardService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = LeaderboardApplication.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:sample-seed-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"
})
class SampleSeedIntegrationTest {

    @Autowired private ExcelImportService excelImportService;
    @Autowired private LeaderboardService leaderboardService;
    @Autowired private StudentRepository studentRepository;
    @Autowired private CodingPlatformRepository codingPlatformRepository;
    @Autowired private PlatformAccountRepository platformAccountRepository;
    @Autowired private PlatformPerformanceRepository platformPerformanceRepository;
    @Autowired private PlatformScoreBandRepository scoreBandRepository;
    @Autowired private TrackingWeekRepository trackingWeekRepository;
    @Autowired private WeeklyPlatformPerformanceRepository weeklyPerformanceRepository;
    @Autowired private ArchivedPlatformPerformanceRepository archivedPerformanceRepository;
    @Autowired private ArchivedAssessmentRepository archivedAssessmentRepository;
    @Autowired private AssessmentRepository assessmentRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlatformTransactionManager transactionManager;

    @BeforeEach
    void resetDatabase() throws IOException {
        Integer viewCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.VIEWS WHERE TABLE_NAME = 'V_STUDENT_OVERALL_SCORES'",
                Integer.class
        );
        if (viewCount != null && viewCount > 0) {
            jdbcTemplate.execute("DROP VIEW v_student_overall_scores CASCADE");
        } else {
            jdbcTemplate.execute("DROP TABLE IF EXISTS v_student_overall_scores");
        }

        jdbcTemplate.update("DELETE FROM archived_assessments");
        jdbcTemplate.update("DELETE FROM archived_platform_performance");
        jdbcTemplate.update("DELETE FROM assessments");
        jdbcTemplate.update("DELETE FROM weekly_platform_performance");
        jdbcTemplate.update("DELETE FROM platform_performance");
        jdbcTemplate.update("DELETE FROM platform_accounts");
        jdbcTemplate.update("DELETE FROM students");
        jdbcTemplate.update("DELETE FROM tracking_weeks");
        scoreBandRepository.deleteAll();

        CodingPlatform leetCode = ensurePlatform("LeetCode", 30);
        CodingPlatform skillRack = ensurePlatform("SkillRack", 10);
        CodingPlatform codeforces = ensurePlatform("Codeforces", 20);
        CodingPlatform atCoder = ensurePlatform("AtCoder", 20);
        ensurePlatform("Digri", 20);

        seedBand(leetCode, "global_rank", 1, 100);
        seedBand(leetCode, "global_rank", 125000, 80);
        seedBand(leetCode, "global_rank", 235000, 60);
        seedBand(leetCode, "global_rank", 440000, 40);
        seedBand(leetCode, "global_rank", 730000, 20);
        seedBand(leetCode, "global_rank", 2000000, 5);
        seedBand(leetCode, "problems_solved", 0, 0);
        seedBand(leetCode, "problems_solved", 60, 20);
        seedBand(leetCode, "problems_solved", 125, 40);
        seedBand(leetCode, "problems_solved", 235, 60);
        seedBand(leetCode, "problems_solved", 400, 80);
        seedBand(leetCode, "problems_solved", 800, 100);

        seedBand(skillRack, "global_rank", 1, 100);
        seedBand(skillRack, "global_rank", 20000, 80);
        seedBand(skillRack, "global_rank", 50000, 60);
        seedBand(skillRack, "global_rank", 100000, 40);
        seedBand(skillRack, "global_rank", 160000, 20);
        seedBand(skillRack, "global_rank", 400000, 5);
        seedBand(skillRack, "points", 0, 0);
        seedBand(skillRack, "points", 950, 20);
        seedBand(skillRack, "points", 1900, 40);
        seedBand(skillRack, "points", 2700, 60);
        seedBand(skillRack, "points", 3500, 80);
        seedBand(skillRack, "points", 7500, 100);

        seedBand(codeforces, "global_rank", 1000, 100);
        seedBand(codeforces, "global_rank", 5000, 85);
        seedBand(codeforces, "global_rank", 15000, 70);
        seedBand(codeforces, "global_rank", 40000, 50);
        seedBand(codeforces, "global_rank", 80000, 30);
        seedBand(codeforces, "global_rank", 150000, 10);
        seedBand(codeforces, "contest_rating", 600, 10);
        seedBand(codeforces, "contest_rating", 900, 30);
        seedBand(codeforces, "contest_rating", 1200, 50);
        seedBand(codeforces, "contest_rating", 1500, 70);
        seedBand(codeforces, "contest_rating", 1800, 85);
        seedBand(codeforces, "contest_rating", 2100, 100);

        seedBand(atCoder, "global_rank", 500, 100);
        seedBand(atCoder, "global_rank", 2500, 85);
        seedBand(atCoder, "global_rank", 8000, 70);
        seedBand(atCoder, "global_rank", 20000, 50);
        seedBand(atCoder, "global_rank", 45000, 30);
        seedBand(atCoder, "global_rank", 90000, 10);
        seedBand(atCoder, "contest_rating", 100, 10);
        seedBand(atCoder, "contest_rating", 400, 30);
        seedBand(atCoder, "contest_rating", 800, 50);
        seedBand(atCoder, "contest_rating", 1200, 70);
        seedBand(atCoder, "contest_rating", 1600, 85);
        seedBand(atCoder, "contest_rating", 2000, 100);

        applySchemaViews();
    }

    @Test
    void sampleDataFivePlatformBatchImportsCleanly() throws Exception {
        Path sampleDir = Path.of("../sample-data").toAbsolutePath().normalize();
        assertTrue(Files.isDirectory(sampleDir), "Expected sample-data directory at " + sampleDir);

        MockMultipartFile[] files = {
                multipart(sampleDir.resolve("LeetCode_Sample.xlsx")),
                multipart(sampleDir.resolve("PGP_SkillRack_Sample.xlsx")),
                multipart(sampleDir.resolve("Codeforces_Sample.xlsx")),
                multipart(sampleDir.resolve("AtCoder_Sample.xlsx")),
                multipart(sampleDir.resolve("Digri_Sample.xlsx"))
        };

        BatchUploadResponseDto response = excelImportService.importBatch(
                files, LocalDate.parse("2026-11-13"), null
        );

        assertEquals(5, response.totalFilesProcessed());
        assertTrue(response.results().stream().allMatch(r -> "SUCCESS".equals(r.status())));
        assertEquals(120, studentRepository.count());
        assertEquals(600, weeklyPerformanceRepository.count());
        assertEquals(120, assessmentRepository.count());
        assertEquals(600, platformPerformanceRepository.count());

        var page = leaderboardService.getCollegeToppers(PageRequest.of(0, 10));
        assertEquals(120, page.getTotalElements());
        LeaderboardRowDto top = page.getContent().get(0);
        assertNotNull(top.getOverallScore());
        assertNotNull(top.getCategory());
        assertEquals(480, platformAccountRepository.count());
        assertCompleteFivePlatformCoverage(1);
    }

    @Test
    void generatedSampleSnapshotsSeedFiveActiveWeeksAndRollOverOnWeekSix() throws Exception {
        Path snapshotDir = Path.of("../sample-data/snapshots").toAbsolutePath().normalize();
        assertTrue(Files.isDirectory(snapshotDir), "Expected sample-data snapshots directory at " + snapshotDir);

        ExcelDatabaseSeeder seeder = new ExcelDatabaseSeeder(
                excelImportService,
                studentRepository,
                platformAccountRepository,
                platformPerformanceRepository,
                assessmentRepository,
                trackingWeekRepository,
                weeklyPerformanceRepository,
                archivedPerformanceRepository,
                archivedAssessmentRepository,
                snapshotDir.toString()
        );

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> seeder.seed());

        assertEquals(5, trackingWeekRepository.count());
        assertEquals(5, trackingWeekRepository.countByActiveTrue());
        for (String activeWeekId : List.of("2026-10-09", "2026-10-16", "2026-10-23", "2026-10-30", "2026-11-06")) {
            assertTrue(trackingWeekRepository.findById(activeWeekId).orElseThrow().isActive());
        }
        assertEquals(120, studentRepository.count());
        assertEquals(3000, weeklyPerformanceRepository.count());
        assertEquals(600, assessmentRepository.count());
        assertEquals(600, platformPerformanceRepository.count());
        assertEquals(480, platformAccountRepository.count());
        assertEquals(0, archivedPerformanceRepository.count());
        assertEquals(0, archivedAssessmentRepository.count());
        assertCompleteFivePlatformCoverage(5);

        String sampleRollNo = "23AD001";
        BigDecimal preScore = queryOverallScore(sampleRollNo);
        BigDecimal preDigriAvg = queryActiveDigriAverage(sampleRollNo);
        assertNotNull(preScore);
        assertNotNull(preDigriAvg);

        Path sampleDir = Path.of("../sample-data").toAbsolutePath().normalize();
        MockMultipartFile[] weekSixFiles = {
                multipart(sampleDir.resolve("LeetCode_Sample.xlsx")),
                multipart(sampleDir.resolve("PGP_SkillRack_Sample.xlsx")),
                multipart(sampleDir.resolve("Codeforces_Sample.xlsx")),
                multipart(sampleDir.resolve("AtCoder_Sample.xlsx")),
                multipart(sampleDir.resolve("Digri_Sample.xlsx"))
        };

        BatchUploadResponseDto rollover = excelImportService.importBatch(
                weekSixFiles, LocalDate.parse("2026-11-13"), null
        );

        assertTrue(rollover.archiveRolloverOccurred());
        assertEquals(5, rollover.totalFilesProcessed());
        assertTrue(rollover.results().stream().allMatch(r -> "SUCCESS".equals(r.status())));

        assertEquals(6, trackingWeekRepository.count());
        assertEquals(5, trackingWeekRepository.countByActiveTrue());
        var archivedWeek = trackingWeekRepository.findById("2026-10-09").orElseThrow();
        assertFalse(archivedWeek.isActive());
        assertNotNull(archivedWeek.getArchivedAt());
        for (String activeWeekId : List.of("2026-10-16", "2026-10-23", "2026-10-30", "2026-11-06", "2026-11-13")) {
            assertTrue(trackingWeekRepository.findById(activeWeekId).orElseThrow().isActive());
        }

        assertEquals(600, archivedPerformanceRepository.count());
        assertEquals(600, archivedPerformanceRepository.countByWeekId("2026-10-09"));
        assertEquals(120, archivedAssessmentRepository.count());
        assertEquals(120, archivedAssessmentRepository.countByWeekId("2026-10-09"));
        assertEquals(3000, weeklyPerformanceRepository.count());
        assertEquals(600, assessmentRepository.count());

        BigDecimal postScore = queryOverallScore(sampleRollNo);
        BigDecimal postDigriAvg = queryActiveDigriAverage(sampleRollNo);
        BigDecimal weeksTwoToSixAvg = jdbcTemplate.queryForObject(
                "SELECT AVG(a.score) FROM assessments a "
                        + "JOIN students s ON s.id = a.student_id "
                        + "WHERE s.register_number = ? "
                        + "AND a.week_id IN ('2026-10-16', '2026-10-23', '2026-10-30', '2026-11-06', '2026-11-13')",
                BigDecimal.class,
                sampleRollNo
        );
        BigDecimal weekSixExpectedScore = jdbcTemplate.queryForObject(
                "SELECT ROUND((("
                        + "(SELECT normalized_score FROM weekly_platform_performance w JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + " JOIN students s ON s.id = w.student_id WHERE s.register_number = ? AND w.week_id = '2026-11-13' AND cp.platform_name = 'LeetCode') * 30.00"
                        + " + (SELECT normalized_score FROM weekly_platform_performance w JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + " JOIN students s ON s.id = w.student_id WHERE s.register_number = ? AND w.week_id = '2026-11-13' AND cp.platform_name = 'SkillRack') * 10.00"
                        + " + (SELECT normalized_score FROM weekly_platform_performance w JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + " JOIN students s ON s.id = w.student_id WHERE s.register_number = ? AND w.week_id = '2026-11-13' AND cp.platform_name = 'Codeforces') * 20.00"
                        + " + (SELECT normalized_score FROM weekly_platform_performance w JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + " JOIN students s ON s.id = w.student_id WHERE s.register_number = ? AND w.week_id = '2026-11-13' AND cp.platform_name = 'AtCoder') * 20.00"
                        + " + (? * 20.00)"
                        + ") / 100.00)::numeric, 2)",
                BigDecimal.class,
                sampleRollNo, sampleRollNo, sampleRollNo, sampleRollNo, weeksTwoToSixAvg
        );

        assertNotNull(postScore);
        assertNotNull(postDigriAvg);
        assertEquals(0, postDigriAvg.compareTo(weeksTwoToSixAvg));
        assertEquals(0, postScore.compareTo(weekSixExpectedScore));
        assertNotEquals(0, preDigriAvg.compareTo(postDigriAvg));
        assertNotEquals(0, preScore.compareTo(postScore));
        assertCompleteFivePlatformCoverage(5);
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM archived_platform_performance WHERE normalized_score IS NULL",
                Integer.class
        ));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM archived_platform_performance a JOIN coding_platforms cp ON cp.id = a.platform_id "
                        + "WHERE UPPER(cp.platform_name) = 'SKILLRACK' AND a.assessment_score IS NOT NULL",
                Integer.class
        ));
        var sampleDetail = jdbcTemplate.queryForMap(
                "SELECT v.register_number, v.overall_score, v.category, "
                        + "MAX(w.normalized_score) FILTER (WHERE UPPER(cp.platform_name) = 'LEETCODE') AS lc_score, "
                        + "MAX(w.global_rank) FILTER (WHERE UPPER(cp.platform_name) = 'LEETCODE') AS lc_rank, "
                        + "MAX(w.contest_rating) FILTER (WHERE UPPER(cp.platform_name) = 'LEETCODE') AS lc_rating, "
                        + "MAX(w.normalized_score) FILTER (WHERE UPPER(cp.platform_name) = 'SKILLRACK') AS sr_score, "
                        + "MAX(w.global_rank) FILTER (WHERE UPPER(cp.platform_name) = 'SKILLRACK') AS sr_rank, "
                        + "MAX(w.rating) FILTER (WHERE UPPER(cp.platform_name) = 'SKILLRACK') AS sr_points, "
                        + "MAX(w.normalized_score) FILTER (WHERE UPPER(cp.platform_name) = 'CODEFORCES') AS cf_score, "
                        + "MAX(w.global_rank) FILTER (WHERE UPPER(cp.platform_name) = 'CODEFORCES') AS cf_rank, "
                        + "MAX(w.contest_rating) FILTER (WHERE UPPER(cp.platform_name) = 'CODEFORCES') AS cf_rating, "
                        + "MAX(w.normalized_score) FILTER (WHERE UPPER(cp.platform_name) = 'ATCODER') AS ac_score, "
                        + "MAX(w.global_rank) FILTER (WHERE UPPER(cp.platform_name) = 'ATCODER') AS ac_rank, "
                        + "MAX(w.contest_rating) FILTER (WHERE UPPER(cp.platform_name) = 'ATCODER') AS ac_rating, "
                        + "MAX(w.normalized_score) FILTER (WHERE UPPER(cp.platform_name) = 'DIGRI') AS dg_week_score "
                        + "FROM v_student_overall_scores v "
                        + "JOIN students s ON s.id = v.student_id "
                        + "JOIN weekly_platform_performance w ON w.student_id = s.id AND w.week_id = '2026-11-13' "
                        + "JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + "WHERE v.register_number = ? "
                        + "GROUP BY v.register_number, v.overall_score, v.category",
                sampleRollNo
        );
        System.out.println("Rollover sample student " + sampleRollNo
                + ": preDigriAvg=" + preDigriAvg + ", postDigriAvg=" + postDigriAvg
                + ", preOverallScore=" + preScore + ", postOverallScore=" + postScore
                + ", week6Metrics=" + sampleDetail);
    }

    private void assertCompleteFivePlatformCoverage(int expectedWeeks) {
        int expectedPerPlatform = 120 * expectedWeeks;
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM weekly_platform_performance WHERE normalized_score IS NULL",
                Integer.class
        ));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM weekly_platform_performance w JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + "WHERE UPPER(cp.platform_name) IN ('LEETCODE', 'SKILLRACK', 'CODEFORCES', 'ATCODER') "
                        + "AND (w.global_rank IS NULL OR w.global_rank <= 0 OR w.problems_solved IS NULL OR w.problems_solved <= 0)",
                Integer.class
        ));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM weekly_platform_performance w JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + "WHERE UPPER(cp.platform_name) IN ('LEETCODE', 'CODEFORCES', 'ATCODER') "
                        + "AND (w.contest_rating IS NULL OR w.contest_rating <= 0)",
                Integer.class
        ));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM weekly_platform_performance w JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + "WHERE UPPER(cp.platform_name) = 'SKILLRACK' "
                        + "AND (w.rating IS NULL OR w.rating <= 0 OR w.assessment_score IS NOT NULL OR w.contest_rating IS NOT NULL)",
                Integer.class
        ));
        assertEquals(expectedPerPlatform, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM weekly_platform_performance w JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + "WHERE UPPER(cp.platform_name) = 'DIGRI' AND w.assessment_score BETWEEN 0 AND 100 "
                        + "AND w.problems_solved > 0 AND w.normalized_score IS NOT NULL",
                Integer.class
        ));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM platform_performance p JOIN coding_platforms cp ON cp.id = p.platform_id "
                        + "WHERE UPPER(cp.platform_name) = 'SKILLRACK' AND (p.assessment_score IS NOT NULL OR p.contest_rating IS NOT NULL)",
                Integer.class
        ));
        assertEquals(480, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM platform_performance p JOIN coding_platforms cp ON cp.id = p.platform_id "
                        + "WHERE UPPER(cp.platform_name) IN ('LEETCODE', 'SKILLRACK', 'CODEFORCES', 'ATCODER') "
                        + "AND p.global_rank > 0 AND p.problems_solved > 0",
                Integer.class
        ));
        assertEquals(120, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM v_student_overall_scores WHERE overall_score IS NOT NULL AND category IS NOT NULL",
                Integer.class
        ));
    }

    private BigDecimal queryOverallScore(String registerNumber) {
        return jdbcTemplate.queryForObject(
                "SELECT overall_score FROM v_student_overall_scores WHERE register_number = ?",
                BigDecimal.class,
                registerNumber
        );
    }

    private BigDecimal queryActiveDigriAverage(String registerNumber) {
        return jdbcTemplate.queryForObject(
                "SELECT AVG(a.score) FROM assessments a "
                        + "JOIN students s ON s.id = a.student_id "
                        + "JOIN tracking_weeks tw ON tw.week_id = a.week_id "
                        + "WHERE s.register_number = ? AND tw.is_active = TRUE",
                BigDecimal.class,
                registerNumber
        );
    }

    private MockMultipartFile multipart(Path filePath) throws IOException {
        return new MockMultipartFile(
                "files",
                filePath.getFileName().toString(),
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                Files.readAllBytes(filePath)
        );
    }

    private CodingPlatform ensurePlatform(String name, double weight) {
        return codingPlatformRepository.findByPlatformNameIgnoreCase(name)
                .orElseGet(() -> codingPlatformRepository.save(
                        new CodingPlatform(name, BigDecimal.valueOf(weight), true)));
    }

    private void seedBand(CodingPlatform platform, String metricKey, int threshold, int score) {
        scoreBandRepository.save(new PlatformScoreBand(
                platform, metricKey, "GTE", BigDecimal.valueOf(threshold), BigDecimal.valueOf(score)));
    }

    private void applySchemaViews() throws IOException {
        List<String> existingTables = jdbcTemplate.queryForList(
                "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_TYPE = 'BASE TABLE'",
                String.class
        );
        for (String viewName : List.of(
                "v_rank_class_toppers",
                "v_rank_department_year_toppers",
                "v_rank_department_toppers",
                "v_rank_dept_year_toppers",
                "v_rank_dept_toppers",
                "v_rank_year_toppers",
                "v_rank_college_toppers",
                "v_student_overall_scores"
        )) {
            if (existingTables.stream().anyMatch(name -> name.equalsIgnoreCase(viewName))) {
                jdbcTemplate.execute("DROP TABLE IF EXISTS " + viewName + " CASCADE");
            }
        }
        try (var stream = getClass().getResourceAsStream("/db/migration/V1__initial_schema.sql")) {
            assertNotNull(stream);
            String sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            int viewStart = sql.indexOf("DROP VIEW IF EXISTS v_rank_class_toppers CASCADE;");
            assertTrue(viewStart >= 0);
            jdbcTemplate.execute(sql.substring(viewStart));
        }
    }
}

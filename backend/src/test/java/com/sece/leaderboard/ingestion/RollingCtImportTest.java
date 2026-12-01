package com.sece.leaderboard.ingestion;

import com.sece.leaderboard.dto.UploadResponseDto;
import com.sece.leaderboard.dto.BatchUploadResponseDto;
import com.sece.leaderboard.dto.LeaderboardRowDto;
import com.sece.leaderboard.entity.PlatformAccount;
import com.sece.leaderboard.entity.CodingPlatform;
import com.sece.leaderboard.entity.PlatformPerformance;
import com.sece.leaderboard.entity.PlatformScoreBand;
import com.sece.leaderboard.entity.Student;
import com.sece.leaderboard.leaderboard.LeaderboardApplication;
import com.sece.leaderboard.repository.*;
import com.sece.leaderboard.service.ExcelDatabaseSeeder;
import com.sece.leaderboard.service.ExcelImportService;
import com.sece.leaderboard.service.LeaderboardService;
import com.sece.leaderboard.exception.BatchUploadException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sece.leaderboard.controller.AdminController;
import com.sece.leaderboard.controller.LeaderboardController;
import com.sece.leaderboard.controller.StudentController;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = LeaderboardApplication.class)
class RollingCtImportTest {

    @Autowired private ExcelImportService excelImportService;
    @Autowired private AdminController adminController;
    @Autowired private StudentController studentController;
    @Autowired private LeaderboardService leaderboardService;
    @Autowired private StudentRepository studentRepository;
    @Autowired private CodingPlatformRepository codingPlatformRepository;
    @Autowired private PlatformAccountRepository platformAccountRepository;
    @Autowired private PlatformScoreBandRepository scoreBandRepository;
    @Autowired private TrackingWeekRepository trackingWeekRepository;
    @Autowired private WeeklyPlatformPerformanceRepository weeklyPerformanceRepository;
    @Autowired private ArchivedPlatformPerformanceRepository archivedPerformanceRepository;
    @Autowired private ArchivedAssessmentRepository archivedAssessmentRepository;
    @Autowired private AssessmentRepository assessmentRepository;
    @Autowired private PlatformPerformanceRepository platformPerformanceRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlatformTransactionManager transactionManager;

    @TempDir
    Path tempDirectory;

    @BeforeEach
    void clearDataAndSeedLeetCodeBands() {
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

        CodingPlatform leetCode = platform("LeetCode", 30);
        CodingPlatform skillRack = platform("SkillRack", 10);
        CodingPlatform codeforces = platform("Codeforces", 20);
        CodingPlatform atCoder = platform("AtCoder", 20);
        platform("Digri", 20);
        seedBand(leetCode, "global_rank", "GTE", 1, 100);
        seedBand(leetCode, "global_rank", "GTE", 125000, 80);
        seedBand(leetCode, "global_rank", "GTE", 235000, 60);
        seedBand(leetCode, "global_rank", "GTE", 440000, 40);
        seedBand(leetCode, "global_rank", "GTE", 730000, 20);
        seedBand(leetCode, "global_rank", "GTE", 2000000, 5);
        seedBand(leetCode, "problems_solved", "GTE", 0, 0);
        seedBand(leetCode, "problems_solved", "GTE", 60, 20);
        seedBand(leetCode, "problems_solved", "GTE", 125, 40);
        seedBand(leetCode, "problems_solved", "GTE", 235, 60);
        seedBand(leetCode, "problems_solved", "GTE", 400, 80);
        seedBand(leetCode, "problems_solved", "GTE", 800, 100);
        seedBand(skillRack, "global_rank", "GTE", 1, 100);
        seedBand(skillRack, "global_rank", "GTE", 20000, 80);
        seedBand(skillRack, "global_rank", "GTE", 50000, 60);
        seedBand(skillRack, "global_rank", "GTE", 100000, 40);
        seedBand(skillRack, "global_rank", "GTE", 160000, 20);
        seedBand(skillRack, "global_rank", "GTE", 400000, 5);
        seedBand(skillRack, "points", "GTE", 0, 0);
        seedBand(skillRack, "points", "GTE", 950, 20);
        seedBand(skillRack, "points", "GTE", 1900, 40);
        seedBand(skillRack, "points", "GTE", 2700, 60);
        seedBand(skillRack, "points", "GTE", 3500, 80);
        seedBand(skillRack, "points", "GTE", 7500, 100);

        seedBand(codeforces, "global_rank", "LTE", 1000, 100);
        seedBand(codeforces, "global_rank", "LTE", 5000, 85);
        seedBand(codeforces, "global_rank", "LTE", 15000, 70);
        seedBand(codeforces, "global_rank", "LTE", 40000, 50);
        seedBand(codeforces, "global_rank", "LTE", 80000, 30);
        seedBand(codeforces, "global_rank", "LTE", 150000, 10);
        seedBand(codeforces, "contest_rating", "GTE", 600, 10);
        seedBand(codeforces, "contest_rating", "GTE", 900, 30);
        seedBand(codeforces, "contest_rating", "GTE", 1200, 50);
        seedBand(codeforces, "contest_rating", "GTE", 1500, 70);
        seedBand(codeforces, "contest_rating", "GTE", 1800, 85);
        seedBand(codeforces, "contest_rating", "GTE", 2100, 100);

        seedBand(atCoder, "global_rank", "LTE", 500, 100);
        seedBand(atCoder, "global_rank", "LTE", 2500, 85);
        seedBand(atCoder, "global_rank", "LTE", 8000, 70);
        seedBand(atCoder, "global_rank", "LTE", 20000, 50);
        seedBand(atCoder, "global_rank", "LTE", 45000, 30);
        seedBand(atCoder, "global_rank", "LTE", 90000, 10);
        seedBand(atCoder, "contest_rating", "GTE", 100, 10);
        seedBand(atCoder, "contest_rating", "GTE", 400, 30);
        seedBand(atCoder, "contest_rating", "GTE", 800, 50);
        seedBand(atCoder, "contest_rating", "GTE", 1200, 70);
        seedBand(atCoder, "contest_rating", "GTE", 1600, 85);
        seedBand(atCoder, "contest_rating", "GTE", 2000, 100);
    }

    @Test
    void importsFourSequentialSnapshotsWithWeekKeyedPlatformRows() throws Exception {
        List<LocalDate> weeks = List.of(
                LocalDate.parse("2026-10-09"),
                LocalDate.parse("2026-10-16"),
                LocalDate.parse("2026-10-24"),
                LocalDate.parse("2026-10-30")
        );

        for (LocalDate week : weeks) {
            assertTrue(importWorkbook(leetcodeWorkbook(400000, 100), week).isSuccess());
            assertTrue(importWorkbook(skillRackWorkbook(1000, 30000), week).isSuccess());
        }

        assertEquals(4, trackingWeekRepository.countByActiveTrue());
        assertEquals(8, weeklyPerformanceRepository.count());
        assertEquals(0, archivedPerformanceRepository.count());
        assertEquals(1, studentRepository.count());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT normalized_score FROM weekly_platform_performance w "
                        + "JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + "WHERE cp.platform_name = 'SkillRack' AND w.week_id = '2026-10-30'",
                BigDecimal.class
        ).compareTo(new BigDecimal("73.33")));
    }

    @Test
    void batchUploadPersistsAllFivePlatformsForOneWeek() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");
        BatchUploadResponseDto response = excelImportService.importBatch(
                batchFiles(100000, 3000, 1400, 1100, 72),
                week,
                null
        );

        assertEquals(5, response.totalFilesProcessed());
        assertFalse(response.archiveRolloverOccurred());
        assertTrue(response.results().stream().allMatch(result -> "SUCCESS".equals(result.status())));
        assertEquals(5, weeklyPerformanceRepository.count());
        assertEquals(1, assessmentRepository.count());
        assertEquals(5, platformPerformanceRepository.findByStudentId(
                studentRepository.findAll().get(0).getId()
        ).size());
        assertImportedMetrics("24CS001", "Codeforces", week, 300, 1400, 14000L);
        assertImportedMetrics("24CS001", "AtCoder", week, 250, 1100, 11000L);
        assertEquals("cf-test-student", jdbcTemplate.queryForObject(
                "SELECT pa.platform_username FROM platform_accounts pa "
                        + "JOIN students s ON s.id = pa.student_id "
                        + "JOIN coding_platforms cp ON cp.id = pa.platform_id "
                        + "WHERE s.register_number = '24CS001' AND cp.platform_name = 'Codeforces'",
                String.class
        ));
        assertEquals(week.toString(), assessmentRepository.findAll().get(0).getTrackingWeek().getWeekId());
        assertEquals("Assessment 1", assessmentRepository.findAll().get(0).getAssessmentName());
        assertEquals(72, assessmentRepository.findAll().get(0).getScore().intValue());
    }

    @Test
    void batchUploadEndpointPersistsAllFivePlatformsViaHttp() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");
        MockMvc adminApi = MockMvcBuilders.standaloneSetup(adminController).build();
        MockMultipartFile[] files = batchFiles(100000, 3000, 1400, 1100, 72);

        var requestBuilder = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/v1/admin/upload/batch")
                .file(files[0])
                .file(files[1])
                .file(files[2])
                .file(files[3])
                .file(files[4])
                .param("weekId", week.toString());

        adminApi.perform(requestBuilder)
                .andExpect(status().isOk());

        assertEquals(5, weeklyPerformanceRepository.count());
        assertEquals(1, assessmentRepository.count());
        assertEquals(5, platformPerformanceRepository.findByStudentId(
                studentRepository.findAll().get(0).getId()
        ).size());
        assertImportedMetrics("24CS001", "Codeforces", week, 300, 1400, 14000L);
        assertImportedMetrics("24CS001", "AtCoder", week, 250, 1100, 11000L);
    }

    @Test
    void codeforcesSingleFileImportsFlexibleRanksAndAllPerformanceMetrics() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");
        byte[] workbook = workbookWithSheets(
                new String[][]{
                        {"Register No", "Name", "Handle", "Problems Solved", "Contest Rating", "Global Rank"},
                        {"Register No", "Name", "Codeforces Username", "Codeforces Solved", "Codeforces Rating", "Codeforces Rank"},
                        {"Register No", "Name", "CF Handle", "CF Solved", "CF Rating", "CF Rank"},
                        {"Register No", "Name", "Username", "Solved", "Rating", "Rank"},
                        {"Register No", "Name", "Codeforces Username", "Codeforces Problems Solved", "Codeforces Contest Rating", "World Rank"}
                },
                new Object[][][]{
                        {
                                {"24CS001", "Formatted Rank", "cf-formatted", 321, 1875, "#12,450"},
                                {"24CS002", "Not Available Rank", "cf-na", 123, 1400, "N/A"},
                                {"24CS003", "Zero Rank", "cf-zero", 90, 1100, 0},
                                {"24CS004", "Missing Rank", "cf-missing", 45, 900, null},
                                {"24CS009", "Dash Rank", "cf-dash", 40, 800, "-"},
                                {"24CS010", "EmDash Rank", "cf-emdash", 35, 750, "—"},
                                {"24CS011", "Negative Rank", "cf-neg", 30, 700, -10}
                        },
                        {{"24CS005", "Named Rank", "cf-named", 80, 1000, "#8,765"}},
                        {{"24CS006", "CF Rank Alias", "cf-alias", 70, 950, 4321}},
                        {{"24CS007", "Rank Alias", "cf-generic", 60, 900, "N/A"}},
                        {{"24CS008", "World Rank Alias", "cf-world", 50, 850, 9876}}
                }
        );

        UploadResponseDto response = excelImportService.importExcelFile(
                multipart("codeforces.xlsx", workbook), week
        );

        assertTrue(response.isSuccess(), response.getMessage());
        assertEquals(11, weeklyPerformanceRepository.count());
        assertImportedMetrics("24CS001", "Codeforces", week, 321, 1875, 12450L);
        assertImportedMetrics("24CS002", "Codeforces", week, 123, 1400, null);
        assertImportedMetrics("24CS003", "Codeforces", week, 90, 1100, null);
        assertImportedMetrics("24CS004", "Codeforces", week, 45, 900, null);
        assertImportedMetrics("24CS009", "Codeforces", week, 40, 800, null);
        assertImportedMetrics("24CS010", "Codeforces", week, 35, 750, null);
        assertImportedMetrics("24CS011", "Codeforces", week, 30, 700, null);
        assertImportedMetrics("24CS005", "Codeforces", week, 80, 1000, 8765L);
        assertImportedMetrics("24CS006", "Codeforces", week, 70, 950, 4321L);
        assertImportedMetrics("24CS007", "Codeforces", week, 60, 900, null);
        assertImportedMetrics("24CS008", "Codeforces", week, 50, 850, 9876L);
        assertEquals("cf-formatted", platformUsername("24CS001", "Codeforces"));
        createScoringView();
        applySkillRackRankView();
        var codeforcesProfile = studentController.getStudentByRegisterNumber("24CS001")
                .getBody().getPlatformMetrics().get("codeforces");
        assertEquals("cf-formatted", codeforcesProfile.getPlatformUsername());
        assertEquals(321, codeforcesProfile.getProblemsSolved());
        assertDecimalEquals(1875, codeforcesProfile.getRating());
        assertEquals(12450L, codeforcesProfile.getGlobalRank());
    }

    @Test
    void atcoderSingleFileImportsFlexibleRanksAndAllPerformanceMetrics() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");
        byte[] workbook = workbookWithSheets(
                new String[][]{
                        {"Register No", "Name", "Username", "Problems Solved", "Contest Rating", "Global Rank"},
                        {"Register No", "Name", "AtCoder ID", "AtCoder Solved", "AtCoder Rating", "AtCoder Rank"},
                        {"Register No", "Name", "Handle", "Solved", "Rating", "AC Rank"}
                },
                new Object[][][]{
                        {
                                {"24CS001", "Generic Headers", "ac-generic", 220, 1620, "25,300"},
                                {"24CS002", "Unavailable Rank", "ac-na", 100, 1200, "N/A"},
                                {"24CS005", "Dash Rank", "ac-dash", 95, 1150, "-"},
                                {"24CS006", "EmDash Rank", "ac-emdash", 85, 1050, "—"}
                        },
                        {{"24CS003", "Named Rank", "ac-named", 180, 1400, "#2,450"}},
                        {{"24CS004", "AC Rank Alias", "ac-alias", 90, 1100, 8100}}
                }
        );

        UploadResponseDto response = excelImportService.importExcelFile(
                multipart("atcoder.xlsx", workbook), week
        );

        assertTrue(response.isSuccess(), response.getMessage());
        assertEquals(6, weeklyPerformanceRepository.count());
        assertImportedMetrics("24CS001", "AtCoder", week, 220, 1620, 25300L);
        assertImportedMetrics("24CS002", "AtCoder", week, 100, 1200, null);
        assertImportedMetrics("24CS005", "AtCoder", week, 95, 1150, null);
        assertImportedMetrics("24CS006", "AtCoder", week, 85, 1050, null);
        assertImportedMetrics("24CS003", "AtCoder", week, 180, 1400, 2450L);
        assertImportedMetrics("24CS004", "AtCoder", week, 90, 1100, 8100L);
        assertEquals("ac-generic", platformUsername("24CS001", "AtCoder"));
        createScoringView();
        applySkillRackRankView();
        var atcoderProfile = studentController.getStudentByRegisterNumber("24CS001")
                .getBody().getPlatformMetrics().get("atcoder");
        assertEquals("ac-generic", atcoderProfile.getPlatformUsername());
        assertEquals(220, atcoderProfile.getProblemsSolved());
        assertDecimalEquals(1620, atcoderProfile.getRating());
        assertEquals(25300L, atcoderProfile.getGlobalRank());
    }

    @Test
    void digriAssessmentNameAndUploadedWeekArePersisted() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");
        byte[] workbook = workbook("Digri",
                new String[]{"Register No", "Name", "Assessment Name", "Assessment Score", "Week ID"},
                new Object[]{"24CS001", "Digri Student", "Weekly Assessment 3", 72, week.toString()});

        UploadResponseDto response = excelImportService.importExcelFile(
                multipart("digri.xlsx", workbook), week
        );

        assertTrue(response.isSuccess(), response.getMessage());
        assertEquals(1, assessmentRepository.count());
        assertEquals("Weekly Assessment 3", assessmentRepository.findAll().get(0).getAssessmentName());
        assertEquals(week.toString(), assessmentRepository.findAll().get(0).getTrackingWeek().getWeekId());
        assertEquals(72, assessmentRepository.findAll().get(0).getScore().intValue());
    }

    @Test
    void multipleFilesForOnePlatformAppendWithinTheBatch() throws Exception {
        BatchUploadResponseDto response = excelImportService.importBatch(
                new org.springframework.web.multipart.MultipartFile[]{
                        multipart("leetcode.xlsx", leetcodeWorkbook(100000, 250)),
                        multipart("skillrack-first.xlsx",
                                skillRackWorkbook("24CS001", "First Student", 3000, 10000)),
                        multipart("skillrack-second.xlsx",
                                skillRackWorkbook("24CS002", "Second Student", 2800, 12000))
                },
                LocalDate.parse("2026-10-09"),
                null
        );

        assertEquals(3, response.totalFilesProcessed());
        assertEquals(2, studentRepository.count());
        assertEquals(3, weeklyPerformanceRepository.count());
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM weekly_platform_performance w "
                        + "JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + "WHERE cp.platform_name = 'SkillRack'",
                Integer.class
        ));
    }

    @Test
    void sameWeekBatchReplacementDoesNotDuplicateRowsOrArchive() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");

        excelImportService.importBatch(batchFiles(400000, 1000, 1200, 900, 62), week, null);
        BatchUploadResponseDto replacement = excelImportService.importBatch(
                batchFiles(100000, 3000, 1500, 1300, 88), week, null
        );

        assertEquals(1, trackingWeekRepository.countByActiveTrue());
        assertEquals(5, weeklyPerformanceRepository.count());
        assertEquals(1, assessmentRepository.count());
        assertEquals(0, archivedPerformanceRepository.count());
        assertEquals(0, archivedAssessmentRepository.count());
        assertFalse(replacement.archiveRolloverOccurred());
        assertEquals(5, replacement.totalFilesProcessed());
        assertEquals(88, assessmentRepository.findAll().get(0).getScore().intValue());
        assertImportedMetrics("24CS001", "Codeforces", week, 300, 1500, 15000L);
        assertImportedMetrics("24CS001", "AtCoder", week, 250, 1300, 13000L);
        assertEquals(100000L, jdbcTemplate.queryForObject(
                "SELECT global_rank FROM weekly_platform_performance w "
                        + "JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + "WHERE cp.platform_name = 'LeetCode'",
                Long.class
        ));
    }

    @Test
    void sixthWeekBatchArchivesOnlyOnce() throws Exception {
        LocalDate firstWeek = LocalDate.parse("2026-10-09");
        for (int i = 0; i < 5; i++) {
            assertTrue(importWorkbook(leetcodeWorkbook(100000 + (i * 1000), 250), firstWeek.plusWeeks(i)).isSuccess());
        }

        BatchUploadResponseDto sixthWeek = excelImportService.importBatch(
                List.of(
                        multipart("leetcode.xlsx", leetcodeWorkbook(90000, 300)),
                        multipart("skillrack.xlsx", skillRackWorkbook(3200, 15000))
                ).toArray(org.springframework.web.multipart.MultipartFile[]::new),
                firstWeek.plusWeeks(5),
                null
        );

        assertTrue(sixthWeek.archiveRolloverOccurred());
        assertEquals(5, trackingWeekRepository.countByActiveTrue());
        assertEquals(1, archivedPerformanceRepository.countByWeekId(firstWeek.toString()));
        assertEquals(6, weeklyPerformanceRepository.count());
    }

    @Test
    void malformedFileRollsBackTheEntireBatch() throws Exception {
        BatchUploadException exception = assertThrows(BatchUploadException.class, () ->
                excelImportService.importBatch(
                        new org.springframework.web.multipart.MultipartFile[]{
                                multipart("leetcode.xlsx", leetcodeWorkbook(100000, 250)),
                                multipart("codeforces.xlsx", "not a workbook".getBytes())
                        },
                        LocalDate.parse("2026-10-09"),
                        null
                )
        );

        assertTrue(exception.getMessage().contains("codeforces.xlsx"));
        assertEquals("ROLLED_BACK", exception.getResponse().results().get(0).status());
        assertEquals("FAILED", exception.getResponse().results().get(1).status());
        assertEquals(0, trackingWeekRepository.count());
        assertEquals(0, studentRepository.count());
        assertEquals(0, weeklyPerformanceRepository.count());
        assertEquals(0, platformPerformanceRepository.count());
    }

    @Test
    void skillRackFallsBackToPointsWhenRankIsMissing() throws Exception {
        assertTrue(importWorkbook(skillRackWorkbook(3000, 0), LocalDate.parse("2026-10-09")).isSuccess());

        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT normalized_score FROM weekly_platform_performance",
                BigDecimal.class
        ).compareTo(new BigDecimal("67.50")));
    }

    @Test
    void interpolatesPlatformRanksAndFallbackMetricsAtAnchorsAndTails() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");
        byte[] leetCode = workbookWithRows("LeetCode",
                new String[]{"Register No", "Name", "Global Rank", "ALL"},
                new Object[][]{
                        {"24CS001", "LC rank one", 1, 100},
                        {"24CS002", "LC first anchor", 125000, 100},
                        {"24CS003", "LC middle anchor", 730000, 100},
                        {"24CS004", "LC tail", 2000001, 100},
                        {"24CS005", "LC better rank", 3024, 100},
                        {"24CS006", "LC worse rank", 28025, 100},
                        {"24CS007", "LC zero solved", 0, 0},
                        {"24CS008", "LC solved cap", 0, 800},
                        {"24CS009", "LC rank midpoint", 62501, 100},
                        {"24CS010", "LC solved midpoint", 0, 30}
                });
        byte[] skillRack = workbookWithRows("PGP Report",
                new String[]{"Register No", "Name", "Programs Solved", "Points", "SkillRack Rank"},
                new Object[][]{
                        {"24CS101", "SR rank one", 200, null, 1},
                        {"24CS102", "SR first anchor", 200, null, 20000},
                        {"24CS103", "SR middle anchor", 200, null, 160000},
                        {"24CS104", "SR tail", 200, 0, 400001},
                        {"24CS105", "SR zero points", 200, 0, 0},
                        {"24CS106", "SR points cap", 200, 7500, 0},
                        {"24CS107", "SR rank midpoint", 200, null, 35000},
                        {"24CS108", "SR points midpoint", 200, 475, 0}
                });

        assertTrue(importWorkbook(leetCode, week).isSuccess());
        assertTrue(importWorkbook(skillRack, week).isSuccess());

        assertWeeklyScore("24CS001", "LeetCode", week, "100.00");
        assertWeeklyScore("24CS002", "LeetCode", week, "80.00");
        assertWeeklyScore("24CS003", "LeetCode", week, "20.00");
        assertWeeklyScore("24CS004", "LeetCode", week, "5.00");
        BigDecimal betterRankScore = weeklyScore("24CS005", "LeetCode", week);
        BigDecimal worseRankScore = weeklyScore("24CS006", "LeetCode", week);
        assertTrue(betterRankScore.compareTo(worseRankScore) > 0);
        assertNotEquals(0, betterRankScore.compareTo(worseRankScore));
        assertWeeklyScore("24CS007", "LeetCode", week, "0.00");
        assertWeeklyScore("24CS008", "LeetCode", week, "100.00");
        assertWeeklyScore("24CS009", "LeetCode", week, "90.00");
        assertWeeklyScore("24CS010", "LeetCode", week, "10.00");

        assertWeeklyScore("24CS101", "SkillRack", week, "100.00");
        assertWeeklyScore("24CS102", "SkillRack", week, "80.00");
        assertWeeklyScore("24CS103", "SkillRack", week, "20.00");
        assertWeeklyScore("24CS104", "SkillRack", week, "5.00");
        assertWeeklyScore("24CS105", "SkillRack", week, "0.00");
        assertWeeklyScore("24CS106", "SkillRack", week, "100.00");
        assertWeeklyScore("24CS107", "SkillRack", week, "70.00");
        assertWeeklyScore("24CS108", "SkillRack", week, "10.00");
    }

    @Test
    void codeforcesAndAtcoderNormalizeRankPrimaryRatingFallbackAndFivePlatformComposite() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");
        byte[] cfWorkbook = workbookWithRows("Codeforces",
                new String[]{"Register No", "Name", "Handle", "Problems Solved", "Contest Rating", "Global Rank"},
                new Object[][]{
                        {"24CS501", "CF Rank Primary", "cf-501", 300, 1200, 3000},
                        {"24CS502", "CF Rating Fallback", "cf-502", 180, 1650, null},
                        {"24CS503", "CF Zero Rank Fallback", "cf-503", 120, 1500, 0},
                        {"24CS504", "CF Dash Unscored", "cf-504", 20, 0, "-"}
                });
        byte[] acWorkbook = workbookWithRows("AtCoder",
                new String[]{"Register No", "Name", "AtCoder ID", "Problems Solved", "Contest Rating", "Global Rank"},
                new Object[][]{
                        {"24CS501", "AC Rank Primary", "ac-501", 210, 900, 1500},
                        {"24CS502", "AC Rating Fallback", "ac-502", 140, 1000, "N/A"},
                        {"24CS503", "AC Exact Rating", "ac-503", 100, 1200, 0},
                        {"24CS504", "AC Unscored", "ac-504", 10, null, null}
                });
        byte[] lcWorkbook = workbook("LeetCode",
                new String[]{"Register No", "Name", "Global Rank", "ALL"},
                new Object[]{"24CS501", "CF Rank Primary", 1, 500});
        byte[] srWorkbook = workbook("PGP Report",
                new String[]{"Register No", "Name", "Programs Solved", "Points", "Aptitude Score", "SkillRack Rank"},
                new Object[]{"24CS501", "CF Rank Primary", 250, 7500, 95, 1000});
        byte[] digriWorkbook = workbook("Digri assessments",
                new String[]{"Register No", "Name", "Assessment 1"},
                new Object[]{"24CS501", "CF Rank Primary", 80});

        assertTrue(importWorkbook(lcWorkbook, week).isSuccess());
        assertTrue(importWorkbook(srWorkbook, week).isSuccess());
        assertTrue(importWorkbook(cfWorkbook, week).isSuccess());
        assertTrue(importWorkbook(acWorkbook, week).isSuccess());
        assertTrue(importWorkbook(digriWorkbook, week).isSuccess());

        assertWeeklyScore("24CS501", "Codeforces", week, "92.50");
        assertWeeklyScore("24CS502", "Codeforces", week, "77.50");
        assertWeeklyScore("24CS503", "Codeforces", week, "70.00");
        assertNull(weeklyScore("24CS504", "Codeforces", week));

        assertWeeklyScore("24CS501", "AtCoder", week, "92.50");
        assertWeeklyScore("24CS502", "AtCoder", week, "60.00");
        assertWeeklyScore("24CS503", "AtCoder", week, "70.00");
        assertNull(weeklyScore("24CS504", "AtCoder", week));

        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM weekly_platform_performance w JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + "WHERE UPPER(cp.platform_name) = 'SKILLRACK' AND w.assessment_score IS NOT NULL",
                Integer.class
        ));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM platform_performance p JOIN coding_platforms cp ON cp.id = p.platform_id "
                        + "WHERE UPPER(cp.platform_name) = 'SKILLRACK' AND p.assessment_score IS NOT NULL",
                Integer.class
        ));

        createScoringView();
        // (100*30 + 99*10 + 92.50*20 + 92.50*20 + 80*20) / 100 = (3000 + 990 + 1850 + 1850 + 1600) / 100 = 92.90
        assertScoreAndCategory("24CS501", "92.90", "Elite");
    }

    @Test
    void sameWeekUploadReplacesRowsWithoutArchivingOrDuplicating() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");

        assertTrue(importWorkbook(leetcodeWorkbook(400000, 100), week).isSuccess());
        assertTrue(importWorkbook(leetcodeWorkbook(100000, 250), week).isSuccess());

        assertEquals(1, trackingWeekRepository.countByActiveTrue());
        assertEquals(1, weeklyPerformanceRepository.count());
        assertEquals(0, archivedPerformanceRepository.count());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT normalized_score FROM weekly_platform_performance", BigDecimal.class
        ).compareTo(new BigDecimal("84.00")));
        assertEquals(100000L, platformPerformanceRepository.findByStudentId(
                studentRepository.findAll().get(0).getId()
        ).get(0).getGlobalRank());
    }

    @Test
    void duplicateStudentAcrossWorkbookSheetsUpdatesOneWeeklyPlatformRow() throws Exception {
        assertTrue(importWorkbook(
                leetcodeWorkbookWithDuplicateSheets(100000, 250, 90000, 300),
                LocalDate.parse("2026-10-09")
        ).isSuccess());

        assertEquals(1, weeklyPerformanceRepository.count());
        assertEquals(90000L, weeklyPerformanceRepository.findAll().get(0).getGlobalRank());
    }

    @Test
    void sixthWeekArchivesOldestPerformanceAndAssessmentRows() throws Exception {
        LocalDate firstWeek = LocalDate.parse("2026-10-09");

        for (int i = 0; i < 6; i++) {
            LocalDate week = firstWeek.plusWeeks(i);
            assertTrue(importWorkbook(leetcodeWorkbook(100000 + (i * 1000), 250), week).isSuccess());
            assertTrue(importWorkbook(digriWorkbook(50 + i, 70 + i), week).isSuccess());
        }

        assertEquals(5, trackingWeekRepository.countByActiveTrue());
        assertFalse(trackingWeekRepository.findById(firstWeek.toString()).orElseThrow().isActive());
        assertEquals(2, archivedPerformanceRepository.countByWeekId(firstWeek.toString()));
        assertEquals(2, archivedAssessmentRepository.countByWeekId(firstWeek.toString()));
        assertEquals(10, weeklyPerformanceRepository.count());
        assertEquals(10, assessmentRepository.count());
        assertEquals(2, platformPerformanceRepository.findByStudentId(
                studentRepository.findAll().get(0).getId()
        ).size());
    }

    @Test
    void averagesDigriMarksAcrossFiveWeeksAndRenormalizesMissingPlatformWeights() throws Exception {
        LocalDate firstWeek = LocalDate.parse("2026-10-09");
        int[] marks = {40, 50, 60, 70, 80};

        for (int i = 0; i < marks.length; i++) {
            LocalDate week = firstWeek.plusWeeks(i);
            assertTrue(importWorkbook(leetcodeWorkbook(100000, 250), week).isSuccess());
            assertTrue(importWorkbook(digriWorkbook(marks[i]), week).isSuccess());
        }

        createScoringView();
        BigDecimal score = jdbcTemplate.queryForObject(
                "SELECT overall_score FROM v_student_overall_scores WHERE register_number = '24CS001'",
                BigDecimal.class
        );
        String category = jdbcTemplate.queryForObject(
                "SELECT category FROM v_student_overall_scores WHERE register_number = '24CS001'",
                String.class
        );

        assertEquals(0, score.compareTo(new BigDecimal("74.40")));
        assertEquals("Specialist", category);
        assertEquals(5, assessmentRepository.count());
    }

    @Test
    void uploadedPlatformsTreatMissingStudentScoresAsZeroAndPreserveUnscoredStudents() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");
        assertTrue(importWorkbook(scoringLeetCodeWorkbook(), week).isSuccess());
        assertTrue(importWorkbook(scoringSkillRackWorkbook(), week).isSuccess());
        createScoringView();

        assertScoreAndCategory("24CS001", "100.00", "Elite");
        assertScoreAndCategory("24CS002", "75.00", "Specialist");
        assertScoreAndCategory("24CS003", "25.00", "Solver");
        assertNull(jdbcTemplate.queryForObject(
                "SELECT overall_score FROM v_student_overall_scores WHERE register_number = '24CS004'",
                BigDecimal.class
        ));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT category FROM v_student_overall_scores WHERE register_number = '24CS004'",
                String.class
        ));
    }

    @Test
    void digriUploadAddsItsWeightToTheActiveWindowDenominator() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");
        assertTrue(importWorkbook(scoringLeetCodeWorkbook(), week).isSuccess());
        assertTrue(importWorkbook(scoringSkillRackWorkbook(), week).isSuccess());
        assertTrue(importWorkbook(digriWorkbook(60), week).isSuccess());
        createScoringView();

        assertEquals(60, jdbcTemplate.queryForObject(
                "SELECT 30 + 10 + CASE WHEN EXISTS ("
                        + "SELECT 1 FROM assessments a JOIN tracking_weeks tw ON tw.week_id = a.week_id "
                        + "JOIN coding_platforms cp ON cp.id = a.platform_id "
                        + "WHERE tw.is_active = TRUE AND UPPER(cp.platform_name) = 'DIGRI'"
                        + ") THEN 20 ELSE 0 END",
                Integer.class
        ));
        assertScoreAndCategory("24CS001", "86.67", "Elite");
        assertScoreAndCategory("24CS002", "50.00", "Challenger");
        assertScoreAndCategory("24CS003", "16.67", "Starter");
        assertNull(jdbcTemplate.queryForObject(
                "SELECT overall_score FROM v_student_overall_scores WHERE register_number = '24CS004'",
                BigDecimal.class
        ));
    }

    @Test
    void skillRackGlobalRankFlowsFromTheViewIntoLeaderboardDtos() throws Exception {
        assertTrue(importWorkbook(
                skillRackWorkbook("24CS001", "Ranked Student", 3000, 19378),
                LocalDate.parse("2026-10-09")
        ).isSuccess());
        createScoringView();
        applySkillRackRankView();

        LeaderboardRowDto row = leaderboardService.getCollegeToppers(PageRequest.of(0, 5))
                .getContent()
                .get(0);

        assertEquals(19378L, row.getSrGlobalRank());
    }

    @Test
    void yearToppersEndpointRanksAcrossAllAcademicYearsNotDepartments() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");
        jdbcTemplate.update(
                "INSERT INTO tracking_weeks (week_id, week_date, is_active) VALUES (?, ?, TRUE)",
                week.toString(),
                week
        );
        int leetCodeId = platform("LeetCode", 30).getId();

        for (int year = 1; year <= 4; year++) {
            for (int department = 0; department < 2; department++) {
                String dept = department == 0 ? "CSE" : "AIDS";
                Student student = studentRepository.save(new Student(
                        "YEAR" + year + dept,
                        "Year " + year + " " + dept,
                        year,
                        dept,
                        "A",
                        LeaderboardService.inferBatchFromAcademicYear(year)
                ));
                jdbcTemplate.update(
                        "INSERT INTO weekly_platform_performance "
                                + "(student_id, platform_id, week_id, normalized_score, updated_at) VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)",
                        student.getId(),
                        leetCodeId,
                        week.toString(),
                        department == 0 ? new BigDecimal("100.00") : new BigDecimal("80.00")
                );
            }
        }

        createScoringView();
        applySkillRackRankView();

        MockMvc yearToppersApi = MockMvcBuilders.standaloneSetup(
                new LeaderboardController(leaderboardService)
        ).build();
        JsonNode content = new ObjectMapper().readTree(yearToppersApi.perform(
                        get("/api/v1/leaderboard/year-toppers").param("size", "50")
                )
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString())
                .path("content");

        List<JsonNode> firstByYear = new java.util.ArrayList<>();
        for (JsonNode row : content) {
            if (row.path("rank").asLong() == 1) {
                firstByYear.add(row);
            }
        }

        assertEquals(4, firstByYear.size());
        assertEquals(
                java.util.Set.of(1, 2, 3, 4),
                firstByYear.stream().map(row -> row.path("academicYear").asInt())
                        .collect(java.util.stream.Collectors.toSet())
        );
    }

    @Test
    void invalidDigriMarksRollbackWeekAndStudentWrites() throws Exception {
        UploadResponseDto response = importWorkbook(
                digriWorkbook(101),
                LocalDate.parse("2026-10-09")
        );

        assertFalse(response.isSuccess());
        assertFalse(response.getFailedRows().isEmpty());
        assertEquals(0, trackingWeekRepository.count());
        assertEquals(0, studentRepository.count());
        assertEquals(0, assessmentRepository.count());
    }

    @Test
    void malformedWorkbookRollsBackEarlierImportsInTheSeederTransaction() throws Exception {
        Path snapshotFolder = Files.createDirectory(tempDirectory.resolve("score - 09.10.2026"));
        Files.write(snapshotFolder.resolve("snapshot Leetcode.xlsx"), leetcodeWorkbook(100000, 250));
        Files.writeString(snapshotFolder.resolve("snapshot PGP Report.xlsx"), "not a valid workbook");

        ExcelDatabaseSeeder seeder = new ExcelDatabaseSeeder(
                excelImportService,
                studentRepository,
                platformAccountRepository,
                platformPerformanceRepository,
                assessmentRepository,
                trackingWeekRepository,
                weeklyPerformanceRepository,
                tempDirectory.toString()
        );
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        assertThrows(RuntimeException.class, () -> transaction.execute(status -> {
            seeder.seed();
            return null;
        }));

        assertEquals(0, trackingWeekRepository.count());
        assertEquals(0, studentRepository.count());
        assertEquals(0, weeklyPerformanceRepository.count());
        assertEquals(0, platformPerformanceRepository.count());
    }

    @Test
    void seederMergesMultipleBatchReportsForOnePlatformAndWeek() throws Exception {
        Path snapshotFolder = Files.createDirectory(tempDirectory.resolve("score - 09.10.2026"));
        Files.write(snapshotFolder.resolve("snapshot Leetcode.xlsx"), leetcodeWorkbook(100000, 250));
        Files.write(snapshotFolder.resolve("Batch 2023 PGP Report.xlsx"),
                skillRackWorkbook("24CS001", "First Student", 3000, 30000));
        Files.write(snapshotFolder.resolve("Batch 2024 PGP Report.xlsx"),
                skillRackWorkbook("24CS002", "Second Student", 2700, 50000));

        ExcelDatabaseSeeder seeder = new ExcelDatabaseSeeder(
                excelImportService,
                studentRepository,
                platformAccountRepository,
                platformPerformanceRepository,
                assessmentRepository,
                trackingWeekRepository,
                weeklyPerformanceRepository,
                tempDirectory.toString()
        );
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> seeder.seed());

        assertEquals(1, trackingWeekRepository.countByActiveTrue());
        assertEquals(2, studentRepository.count());
        assertEquals(3, weeklyPerformanceRepository.count());
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM weekly_platform_performance w "
                        + "JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + "WHERE cp.platform_name = 'SkillRack' AND w.week_id = '2026-10-09'",
                Integer.class
        ));
    }

    @Test
    void existingDataBackfillUpdatesMatchedRowsAndPreservesLegacyOnlyPerformance() throws Exception {
        CodingPlatform leetCode = platform("LeetCode", 30);
        CodingPlatform skillRack = platform("SkillRack", 10);
        CodingPlatform codeforces = platform("Codeforces", 20);
        Student snapshotStudent = studentRepository.save(
                new Student("24CS001", "Old Student Name", 2, "CSE", "A", "2025-2029")
        );
        Student legacyOnlyStudent = studentRepository.save(
                new Student("22CS999", "Legacy Only Student", 4, "ECE", "B", "2023-2027")
        );
        platformAccountRepository.save(new PlatformAccount(snapshotStudent, leetCode, "old_handle"));

        PlatformPerformance currentLeetCode = new PlatformPerformance(snapshotStudent, leetCode);
        currentLeetCode.setGlobalRank(900000L);
        platformPerformanceRepository.save(currentLeetCode);
        PlatformPerformance currentSkillRack = new PlatformPerformance(snapshotStudent, skillRack);
        currentSkillRack.setGlobalRank(90000L);
        platformPerformanceRepository.save(currentSkillRack);
        PlatformPerformance legacyOnlyPerformance = new PlatformPerformance(legacyOnlyStudent, leetCode);
        legacyOnlyPerformance.setGlobalRank(876543L);
        platformPerformanceRepository.save(legacyOnlyPerformance);
        PlatformPerformance legacyCodeforces = new PlatformPerformance(legacyOnlyStudent, codeforces);
        legacyCodeforces.setRating(BigDecimal.valueOf(1430));
        platformPerformanceRepository.save(legacyCodeforces);

        Path snapshotFolder = Files.createDirectory(tempDirectory.resolve("score - 09.10.2026"));
        Files.write(snapshotFolder.resolve("snapshot Leetcode.xlsx"),
                leetcodeWorkbookWithUsername("new_handle", 400000, 100));
        Files.write(snapshotFolder.resolve("snapshot PGP Report.xlsx"),
                skillRackWorkbook(3000, 30000));

        ExcelDatabaseSeeder seeder = new ExcelDatabaseSeeder(
                excelImportService,
                studentRepository,
                platformAccountRepository,
                platformPerformanceRepository,
                assessmentRepository,
                trackingWeekRepository,
                weeklyPerformanceRepository,
                tempDirectory.toString()
        );
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> seeder.backfillExistingData());

        assertEquals(2, studentRepository.count());
        assertEquals(1, platformAccountRepository.count());
        assertEquals("new_handle", platformAccountRepository.findAll().get(0).getPlatformUsername());
        assertEquals(4, platformPerformanceRepository.count());
        assertEquals(876543L, platformPerformanceRepository
                .findByStudentId(legacyOnlyStudent.getId()).stream()
                .filter(row -> row.getPlatform().getId().equals(leetCode.getId()))
                .findFirst().orElseThrow().getGlobalRank());
        assertEquals(1430, platformPerformanceRepository
                .findByStudentId(legacyOnlyStudent.getId()).stream()
                .filter(row -> row.getPlatform().getId().equals(codeforces.getId()))
                .findFirst().orElseThrow().getRating().intValue());
        assertEquals(400000L, platformPerformanceRepository
                .findByStudentId(snapshotStudent.getId()).stream()
                .filter(row -> row.getPlatform().getId().equals(leetCode.getId()))
                .findFirst().orElseThrow().getGlobalRank());
        assertEquals(2, weeklyPerformanceRepository.count());
    }

    private UploadResponseDto importWorkbook(byte[] workbook, LocalDate week) {
        return excelImportService.importExcelFile(new ByteArrayInputStream(workbook), week);
    }

    private CodingPlatform platform(String name, int weight) {
        return codingPlatformRepository.findByPlatformNameIgnoreCase(name)
                .orElseGet(() -> codingPlatformRepository.save(
                        new CodingPlatform(name, BigDecimal.valueOf(weight), true)
                ));
    }

    private void seedBand(CodingPlatform platform, String metric, String operator, int threshold, int score) {
        scoreBandRepository.save(new PlatformScoreBand(
                platform,
                metric,
                operator,
                BigDecimal.valueOf(threshold),
                BigDecimal.valueOf(score)
        ));
    }

    private byte[] leetcodeWorkbook(long rank, int solved) throws Exception {
        return workbook("LeetCode", new String[]{"Register No", "Name", "Global Rank", "ALL"},
                new Object[]{"24CS001", "Test Student", rank, solved});
    }

    private byte[] leetcodeWorkbookWithUsername(String username, long rank, int solved) throws Exception {
        return workbook("LeetCode",
                new String[]{"Register No", "Name", "LeetCode ID", "Global Rank", "ALL"},
                new Object[]{"24CS001", "Updated Student Name", username, rank, solved});
    }

    private byte[] leetcodeWorkbookWithDuplicateSheets(long firstRank, int firstSolved,
                                                       long secondRank, int secondSolved) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            addLeetCodeSheet(workbook, "23-27 LeetCode", firstRank, firstSolved);
            addLeetCodeSheet(workbook, "24-28 LeetCode", secondRank, secondSolved);
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private void addLeetCodeSheet(XSSFWorkbook workbook, String sheetName, long rank, int solved) {
        Sheet sheet = workbook.createSheet(sheetName);
        Row header = sheet.createRow(0);
        String[] headers = {"Register No", "Name", "Global Rank", "ALL"};
        for (int i = 0; i < headers.length; i++) {
            header.createCell(i).setCellValue(headers[i]);
        }
        Row data = sheet.createRow(1);
        data.createCell(0).setCellValue("24CS001");
        data.createCell(1).setCellValue("Test Student");
        data.createCell(2).setCellValue(rank);
        data.createCell(3).setCellValue(solved);
    }

    private byte[] skillRackWorkbook(int points, long rank) throws Exception {
        return skillRackWorkbook("24CS001", "Test Student", points, rank);
    }

    private byte[] skillRackWorkbook(String registerNumber, String name, int points, long rank) throws Exception {
        return workbook("PGP Report",
                new String[]{"Register No", "Name", "Programs Solved", "Points", "SkillRack Rank"},
                new Object[]{registerNumber, name, 200, points, rank});
    }

    private byte[] digriWorkbook(int... marks) throws Exception {
        String[] headers = new String[marks.length + 2];
        Object[] values = new Object[marks.length + 2];
        headers[0] = "Register No";
        headers[1] = "Name";
        values[0] = "24CS001";
        values[1] = "Test Student";
        for (int i = 0; i < marks.length; i++) {
            headers[i + 2] = "Assessment " + (i + 1);
            values[i + 2] = marks[i];
        }
        return workbook("Digri assessments", headers, values);
    }

    private byte[] workbook(String sheetName, String[] headers, Object[] values) throws Exception {
        return workbookWithRows(sheetName, headers, new Object[][]{values});
    }

    private byte[] workbookWithSheets(String[][] headers, Object[][][] rows) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            for (int i = 0; i < headers.length; i++) {
                addSheet(workbook, "Sheet " + (i + 1), headers[i], rows[i]);
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private void addSheet(XSSFWorkbook workbook, String name, String[] headers, Object[][] rows) {
        Sheet sheet = workbook.createSheet(name);
        Row header = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            header.createCell(i).setCellValue(headers[i]);
        }
        for (int rowIndex = 0; rowIndex < rows.length; rowIndex++) {
            Row data = sheet.createRow(rowIndex + 1);
            for (int i = 0; i < rows[rowIndex].length; i++) {
                Object value = rows[rowIndex][i];
                if (value instanceof Number number) {
                    data.createCell(i).setCellValue(number.doubleValue());
                } else if (value != null) {
                    data.createCell(i).setCellValue(value.toString());
                }
            }
        }
    }

    private byte[] scoringLeetCodeWorkbook() throws Exception {
        return workbookWithRows("LeetCode",
                new String[]{"Register No", "Name", "Global Rank", "ALL"},
                new Object[][]{
                        {"24CS001", "Both Scored", 1, 500},
                        {"24CS002", "LeetCode Only", 1, 500},
                        {"24CS003", "SkillRack Only", null, null},
                        {"24CS004", "Unscored", null, null}
                });
    }

    private byte[] scoringSkillRackWorkbook() throws Exception {
        return workbookWithRows("PGP Report",
                new String[]{"Register No", "Name", "Programs Solved", "Points", "SkillRack Rank"},
                new Object[][]{
                        {"24CS001", "Both Scored", 200, 7500, null},
                        {"24CS002", "LeetCode Only", 200, null, null},
                        {"24CS003", "SkillRack Only", 200, 7500, null},
                        {"24CS004", "Unscored", 200, null, null}
                });
    }

    private byte[] workbookWithRows(String sheetName, String[] headers, Object[][] rows) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(sheetName);
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            for (int rowIndex = 0; rowIndex < rows.length; rowIndex++) {
                Row data = sheet.createRow(rowIndex + 1);
                for (int i = 0; i < rows[rowIndex].length; i++) {
                    Object value = rows[rowIndex][i];
                    if (value instanceof Number number) {
                        data.createCell(i).setCellValue(number.doubleValue());
                    } else if (value != null) {
                        data.createCell(i).setCellValue(value.toString());
                    }
                }
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private void assertScoreAndCategory(String registerNumber, String expectedScore, String expectedCategory) {
        BigDecimal actualScore = jdbcTemplate.queryForObject(
                "SELECT overall_score FROM v_student_overall_scores WHERE register_number = ?",
                BigDecimal.class,
                registerNumber
        );
        assertNotNull(actualScore);
        assertEquals(0, actualScore.compareTo(new BigDecimal(expectedScore)));
        assertEquals(expectedCategory, jdbcTemplate.queryForObject(
                "SELECT category FROM v_student_overall_scores WHERE register_number = ?",
                String.class,
                registerNumber
        ));
    }

    private void assertWeeklyScore(String registerNumber, String platformName, LocalDate week, String expected) {
        assertEquals(0, weeklyScore(registerNumber, platformName, week).compareTo(new BigDecimal(expected)));
    }

    private BigDecimal weeklyScore(String registerNumber, String platformName, LocalDate week) {
        return jdbcTemplate.queryForObject(
                "SELECT w.normalized_score FROM weekly_platform_performance w "
                        + "JOIN students s ON s.id = w.student_id "
                        + "JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + "WHERE s.register_number = ? AND cp.platform_name = ? AND w.week_id = ?",
                BigDecimal.class,
                registerNumber,
                platformName,
                week.toString()
        );
    }

    private void assertImportedMetrics(String registerNumber, String platformName, LocalDate week,
                                       int solved, int rating, Long globalRank) {
        String identity = "JOIN students s ON s.id = p.student_id "
                + "JOIN coding_platforms cp ON cp.id = p.platform_id "
                + "WHERE s.register_number = ? AND cp.platform_name = ? ";
        Object[] args = {registerNumber, platformName};
        assertEquals(solved, jdbcTemplate.queryForObject(
                "SELECT p.problems_solved FROM platform_performance p " + identity,
                Integer.class, args
        ));
        BigDecimal currentRating = jdbcTemplate.queryForObject(
                "SELECT p.rating FROM platform_performance p " + identity,
                BigDecimal.class, args
        );
        assertDecimalEquals(rating, currentRating);
        assertEquals(globalRank, jdbcTemplate.queryForObject(
                "SELECT p.global_rank FROM platform_performance p " + identity,
                Long.class, args
        ));
        assertDecimalEquals(rating, jdbcTemplate.queryForObject(
                "SELECT p.contest_rating FROM platform_performance p " + identity,
                BigDecimal.class, args
        ));

        String weeklyIdentity = "JOIN students s ON s.id = w.student_id "
                + "JOIN coding_platforms cp ON cp.id = w.platform_id "
                + "WHERE s.register_number = ? AND cp.platform_name = ? AND w.week_id = ? ";
        Object[] weeklyArgs = {registerNumber, platformName, week.toString()};
        assertEquals(solved, jdbcTemplate.queryForObject(
                "SELECT w.problems_solved FROM weekly_platform_performance w " + weeklyIdentity,
                Integer.class, weeklyArgs
        ));
        assertDecimalEquals(rating, jdbcTemplate.queryForObject(
                "SELECT w.rating FROM weekly_platform_performance w " + weeklyIdentity,
                BigDecimal.class, weeklyArgs
        ));
        assertEquals(globalRank, jdbcTemplate.queryForObject(
                "SELECT w.global_rank FROM weekly_platform_performance w " + weeklyIdentity,
                Long.class, weeklyArgs
        ));
        assertDecimalEquals(rating, jdbcTemplate.queryForObject(
                "SELECT w.contest_rating FROM weekly_platform_performance w " + weeklyIdentity,
                BigDecimal.class, weeklyArgs
        ));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM weekly_platform_performance w " + weeklyIdentity
                        + "AND w.normalized_score IS NOT NULL",
                Integer.class, weeklyArgs
        ));
    }

    private String platformUsername(String registerNumber, String platformName) {
        return jdbcTemplate.queryForObject(
                "SELECT pa.platform_username FROM platform_accounts pa "
                        + "JOIN students s ON s.id = pa.student_id "
                        + "JOIN coding_platforms cp ON cp.id = pa.platform_id "
                        + "WHERE s.register_number = ? AND cp.platform_name = ?",
                String.class,
                registerNumber,
                platformName
        );
    }

    private void assertDecimalEquals(int expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, actual.compareTo(BigDecimal.valueOf(expected)));
    }

    private MockMultipartFile[] batchFiles(int leetCodeRank, int skillRackPoints, int codeforcesRating,
                                           int atCoderRating, int digriMark) throws Exception {
        return new MockMultipartFile[]{
                multipart("leetcode.xlsx", leetcodeWorkbook(leetCodeRank, 250)),
                multipart("skillrack.xlsx", skillRackWorkbook(skillRackPoints, 30000)),
                multipart("codeforces.xlsx", workbook("Codeforces",
                        new String[]{"Register No", "Name", "CF Handle", "Contest Rating", "Problems Solved", "Global Rank"},
                        new Object[]{"24CS001", "Test Student", "cf-test-student", codeforcesRating, 300,
                                "#" + (codeforcesRating * 10)})),
                multipart("atcoder.xlsx", workbook("AtCoder",
                        new String[]{"Register No", "Name", "AtCoder ID", "Contest Rating", "Problems Solved", "World Rank"},
                        new Object[]{"24CS001", "Test Student", "ac-test-student", atCoderRating, 250,
                                atCoderRating * 10})),
                multipart("digri.xlsx", digriWorkbook(digriMark))
        };
    }

    private MockMultipartFile multipart(String fileName, byte[] content) {
        return new MockMultipartFile(
                "files",
                fileName,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                content
        );
    }

    private void createScoringView() throws IOException {
        dropHibernateDummyViewTables();
        try (var migration = getClass().getResourceAsStream("/db/migration/V1__initial_schema.sql")) {
            if (migration == null) {
                throw new IllegalStateException("V1__initial_schema.sql is missing from the test classpath.");
            }
            String sql = new String(migration.readAllBytes(), StandardCharsets.UTF_8);
            int viewStart = sql.indexOf("DROP VIEW IF EXISTS v_rank_class_toppers CASCADE;");
            if (viewStart < 0) {
                throw new IllegalStateException("View definitions missing from V1__initial_schema.sql.");
            }
            jdbcTemplate.execute(sql.substring(viewStart));
        }
    }

    private void applySkillRackRankView() throws IOException {
        createScoringView();
    }

    private void dropHibernateDummyViewTables() {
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
    }
}

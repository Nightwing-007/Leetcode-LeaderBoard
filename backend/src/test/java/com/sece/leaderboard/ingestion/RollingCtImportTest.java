package com.sece.leaderboard.ingestion;

import com.sece.leaderboard.dto.UploadResponseDto;
import com.sece.leaderboard.dto.BatchUploadResponseDto;
import com.sece.leaderboard.entity.PlatformAccount;
import com.sece.leaderboard.entity.CodingPlatform;
import com.sece.leaderboard.entity.PlatformPerformance;
import com.sece.leaderboard.entity.PlatformScoreBand;
import com.sece.leaderboard.entity.Student;
import com.sece.leaderboard.leaderboard.LeaderboardApplication;
import com.sece.leaderboard.repository.*;
import com.sece.leaderboard.service.ExcelDatabaseSeeder;
import com.sece.leaderboard.service.ExcelImportService;
import com.sece.leaderboard.exception.BatchUploadException;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = LeaderboardApplication.class)
class RollingCtImportTest {

    @Autowired private ExcelImportService excelImportService;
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
            jdbcTemplate.execute("DROP VIEW v_student_overall_scores");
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
        platform("Codeforces", 20);
        platform("AtCoder", 20);
        platform("Digri", 20);
        seedBand(leetCode, "global_rank", "LTE", 125000, 100);
        seedBand(leetCode, "global_rank", "LTE", 235000, 75);
        seedBand(leetCode, "global_rank", "LTE", 440000, 55);
        seedBand(leetCode, "global_rank", "LTE", 730000, 35);
        seedBand(leetCode, "global_rank", "GT", 730000, 15);
        seedBand(leetCode, "problems_solved", "GTE", 400, 100);
        seedBand(leetCode, "problems_solved", "GTE", 235, 75);
        seedBand(leetCode, "problems_solved", "GTE", 125, 55);
        seedBand(leetCode, "problems_solved", "GTE", 60, 35);
        seedBand(leetCode, "problems_solved", "GTE", 0, 15);
        seedBand(skillRack, "global_rank", "LTE", 20000, 100);
        seedBand(skillRack, "global_rank", "LTE", 50000, 75);
        seedBand(skillRack, "global_rank", "LTE", 100000, 55);
        seedBand(skillRack, "global_rank", "LTE", 160000, 35);
        seedBand(skillRack, "global_rank", "GT", 160000, 15);
        seedBand(skillRack, "points", "GTE", 3500, 100);
        seedBand(skillRack, "points", "GTE", 2700, 75);
        seedBand(skillRack, "points", "GTE", 1900, 55);
        seedBand(skillRack, "points", "GTE", 950, 35);
        seedBand(skillRack, "points", "GTE", 0, 15);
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
        assertEquals(75, jdbcTemplate.queryForObject(
                "SELECT normalized_score FROM weekly_platform_performance w "
                        + "JOIN coding_platforms cp ON cp.id = w.platform_id "
                        + "WHERE cp.platform_name = 'SkillRack' AND w.week_id = '2026-10-30'",
                BigDecimal.class
        ).intValue());
    }

    @Test
    void batchUploadPersistsAllFivePlatformsForOneWeek() throws Exception {
        BatchUploadResponseDto response = excelImportService.importBatch(
                batchFiles(100000, 3000, 1400, 1100, 72),
                LocalDate.parse("2026-10-09"),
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

        assertEquals(75, jdbcTemplate.queryForObject(
                "SELECT normalized_score FROM weekly_platform_performance",
                BigDecimal.class
        ).intValue());
    }

    @Test
    void sameWeekUploadReplacesRowsWithoutArchivingOrDuplicating() throws Exception {
        LocalDate week = LocalDate.parse("2026-10-09");

        assertTrue(importWorkbook(leetcodeWorkbook(400000, 100), week).isSuccess());
        assertTrue(importWorkbook(leetcodeWorkbook(100000, 250), week).isSuccess());

        assertEquals(1, trackingWeekRepository.countByActiveTrue());
        assertEquals(1, weeklyPerformanceRepository.count());
        assertEquals(0, archivedPerformanceRepository.count());
        assertEquals(100, jdbcTemplate.queryForObject(
                "SELECT normalized_score FROM weekly_platform_performance", BigDecimal.class
        ).intValue());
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

        assertEquals(new BigDecimal("84.00"), score);
        assertEquals("Elite", category);
        assertEquals(5, assessmentRepository.count());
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
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(sheetName);
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            Row data = sheet.createRow(1);
            for (int i = 0; i < values.length; i++) {
                if (values[i] instanceof Number number) {
                    data.createCell(i).setCellValue(number.doubleValue());
                } else {
                    data.createCell(i).setCellValue(values[i].toString());
                }
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private MockMultipartFile[] batchFiles(int leetCodeRank, int skillRackPoints, int codeforcesRating,
                                           int atCoderRating, int digriMark) throws Exception {
        return new MockMultipartFile[]{
                multipart("leetcode.xlsx", leetcodeWorkbook(leetCodeRank, 250)),
                multipart("skillrack.xlsx", skillRackWorkbook(skillRackPoints, 30000)),
                multipart("codeforces.xlsx", workbook("Codeforces",
                        new String[]{"Register No", "Name", "Codeforces Rating", "Codeforces Solved"},
                        new Object[]{"24CS001", "Test Student", codeforcesRating, 300})),
                multipart("atcoder.xlsx", workbook("AtCoder",
                        new String[]{"Register No", "Name", "AtCoder Rating", "AtCoder Solved"},
                        new Object[]{"24CS001", "Test Student", atCoderRating, 250})),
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

    private void createScoringView() {
        jdbcTemplate.execute("""
                CREATE VIEW v_student_overall_scores AS
                WITH latest_active_week AS (
                    SELECT week_id FROM tracking_weeks
                    WHERE is_active = TRUE ORDER BY week_date DESC LIMIT 1
                ),
                weekly_scores AS (
                    SELECT s.id AS student_id,
                        MAX(CASE WHEN UPPER(cp.platform_name) = 'LEETCODE' THEN wpp.normalized_score END) AS score_lc,
                        MAX(CASE WHEN UPPER(cp.platform_name) = 'CODEFORCES' THEN wpp.normalized_score END) AS score_cf,
                        MAX(CASE WHEN UPPER(cp.platform_name) = 'SKILLRACK' THEN wpp.normalized_score END) AS score_sr,
                        MAX(CASE WHEN UPPER(cp.platform_name) = 'ATCODER' THEN wpp.normalized_score END) AS score_ac
                    FROM students s
                    LEFT JOIN latest_active_week lw ON TRUE
                    LEFT JOIN weekly_platform_performance wpp
                        ON wpp.student_id = s.id AND wpp.week_id = lw.week_id
                    LEFT JOIN coding_platforms cp ON cp.id = wpp.platform_id
                    GROUP BY s.id
                ),
                digri_scores AS (
                    SELECT a.student_id, AVG(a.score) AS score_dg
                    FROM assessments a
                    JOIN coding_platforms cp ON cp.id = a.platform_id
                    JOIN tracking_weeks tw ON tw.week_id = a.week_id AND tw.is_active = TRUE
                    WHERE UPPER(cp.platform_name) = 'DIGRI' AND a.score BETWEEN 0 AND 100
                    GROUP BY a.student_id
                ),
                weights AS (
                    SELECT
                        COALESCE(MAX(CASE WHEN UPPER(platform_name) = 'LEETCODE' THEN weight_percentage END), 30) AS w_lc,
                        COALESCE(MAX(CASE WHEN UPPER(platform_name) = 'CODEFORCES' THEN weight_percentage END), 20) AS w_cf,
                        COALESCE(MAX(CASE WHEN UPPER(platform_name) = 'SKILLRACK' THEN weight_percentage END), 10) AS w_sr,
                        COALESCE(MAX(CASE WHEN UPPER(platform_name) = 'ATCODER' THEN weight_percentage END), 20) AS w_ac,
                        COALESCE(MAX(CASE WHEN UPPER(platform_name) = 'DIGRI' THEN weight_percentage END), 20) AS w_dg
                    FROM coding_platforms
                ),
                scores AS (
                    SELECT s.id AS student_id, s.register_number, s.name, s.academic_year,
                        s.department, s.section, s.gender,
                        (
                            COALESCE(ws.score_lc * w.w_lc, 0) +
                            COALESCE(ws.score_cf * w.w_cf, 0) +
                            COALESCE(ws.score_sr * w.w_sr, 0) +
                            COALESCE(ws.score_ac * w.w_ac, 0) +
                            COALESCE(ds.score_dg * w.w_dg, 0)
                        ) / NULLIF(
                            (CASE WHEN ws.score_lc IS NOT NULL THEN w.w_lc ELSE 0 END) +
                            (CASE WHEN ws.score_cf IS NOT NULL THEN w.w_cf ELSE 0 END) +
                            (CASE WHEN ws.score_sr IS NOT NULL THEN w.w_sr ELSE 0 END) +
                            (CASE WHEN ws.score_ac IS NOT NULL THEN w.w_ac ELSE 0 END) +
                            (CASE WHEN ds.score_dg IS NOT NULL THEN w.w_dg ELSE 0 END),
                            0
                        ) AS overall_score
                    FROM students s
                    JOIN weekly_scores ws ON ws.student_id = s.id
                    LEFT JOIN digri_scores ds ON ds.student_id = s.id
                    CROSS JOIN weights w
                )
                SELECT student_id, register_number, name, academic_year, department, section, gender,
                    ROUND(overall_score, 2) AS overall_score,
                    CASE
                        WHEN overall_score >= 80 THEN 'Elite'
                        WHEN overall_score >= 60 THEN 'Specialist'
                        WHEN overall_score >= 40 THEN 'Challenger'
                        WHEN overall_score >= 20 THEN 'Solver'
                        ELSE 'Starter'
                    END AS category
                FROM scores
                """);
    }
}

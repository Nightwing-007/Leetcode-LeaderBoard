package com.sece.leaderboard.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sece.leaderboard.dto.LeaderboardRowDto;
import com.sece.leaderboard.dto.StudentSaveRequest;
import com.sece.leaderboard.entity.ArchivedAssessment;
import com.sece.leaderboard.entity.ArchivedPlatformPerformance;
import com.sece.leaderboard.entity.Assessment;
import com.sece.leaderboard.entity.CodingPlatform;
import com.sece.leaderboard.entity.PlatformPerformance;
import com.sece.leaderboard.entity.PlatformScoreBand;
import com.sece.leaderboard.entity.Student;
import com.sece.leaderboard.entity.TrackingWeek;
import com.sece.leaderboard.entity.WeeklyPlatformPerformance;
import com.sece.leaderboard.exception.GlobalExceptionHandler;
import com.sece.leaderboard.leaderboard.LeaderboardApplication;
import com.sece.leaderboard.repository.ArchivedAssessmentRepository;
import com.sece.leaderboard.repository.ArchivedPlatformPerformanceRepository;
import com.sece.leaderboard.repository.AssessmentRepository;
import com.sece.leaderboard.repository.CodingPlatformRepository;
import com.sece.leaderboard.repository.PlatformAccountRepository;
import com.sece.leaderboard.repository.PlatformPerformanceRepository;
import com.sece.leaderboard.repository.PlatformScoreBandRepository;
import com.sece.leaderboard.repository.StudentRepository;
import com.sece.leaderboard.repository.TrackingWeekRepository;
import com.sece.leaderboard.repository.WeeklyPlatformPerformanceRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = LeaderboardApplication.class)
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:pass1-hardening-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"
})
class Pass1HardeningIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private CodingPlatformRepository codingPlatformRepository;
    @Autowired private PlatformScoreBandRepository scoreBandRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private PlatformAccountRepository platformAccountRepository;
    @Autowired private PlatformPerformanceRepository platformPerformanceRepository;
    @Autowired private WeeklyPlatformPerformanceRepository weeklyPerformanceRepository;
    @Autowired private TrackingWeekRepository trackingWeekRepository;
    @Autowired private AssessmentRepository assessmentRepository;
    @Autowired private ArchivedPlatformPerformanceRepository archivedPerformanceRepository;
    @Autowired private ArchivedAssessmentRepository archivedAssessmentRepository;
    @Autowired private GlobalExceptionHandler globalExceptionHandler;

    @BeforeEach
    void resetDatabaseAndViews() throws IOException {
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

        seedBand(leetCode, "global_rank", "GTE", 1, 100);
        seedBand(leetCode, "global_rank", "GTE", 125000, 80);
        seedBand(leetCode, "global_rank", "GTE", 235000, 60);
        seedBand(leetCode, "global_rank", "GTE", 440000, 40);
        seedBand(leetCode, "global_rank", "GTE", 730000, 20);
        seedBand(leetCode, "problems_solved", "GTE", 0, 0);
        seedBand(leetCode, "problems_solved", "GTE", 125, 40);
        seedBand(leetCode, "problems_solved", "GTE", 400, 80);
        seedBand(leetCode, "problems_solved", "GTE", 800, 100);

        seedBand(skillRack, "global_rank", "GTE", 1, 100);
        seedBand(skillRack, "global_rank", "GTE", 20000, 80);
        seedBand(skillRack, "global_rank", "GTE", 50000, 60);
        seedBand(skillRack, "global_rank", "GTE", 100000, 40);
        seedBand(skillRack, "points", "GTE", 0, 0);
        seedBand(skillRack, "points", "GTE", 1900, 40);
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

        applySchemaViews("/db/migration/V1__initial_schema.sql");
    }

    @Test
    void uploadExcelRequiresJwtAuthAndAcceptsValidLoginToken() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "codeforces.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                workbook("Codeforces",
                        new String[]{"Register No", "Name", "CF Handle", "Contest Rating", "Problems Solved", "Global Rank"},
                        new Object[][]{{"24CS101", "Auth Tester", "cf-auth", 1500, 220, "#9,500"}})
        );

        mockMvc.perform(multipart("/api/v1/admin/upload-excel")
                        .file(file)
                        .param("weekId", "2026-10-09"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", "admin", "password", "wrong-pass"))))
                .andExpect(status().isUnauthorized());

        String token = loginAsAdmin();

        mockMvc.perform(multipart("/api/v1/admin/upload-excel")
                        .file(file)
                        .param("weekId", "2026-10-09")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertEquals(1, weeklyPerformanceRepository.count());
    }

    @Test
    void syncLeetcodeEndpointReturns501NotImplemented() throws Exception {
        String token = loginAsAdmin();

        mockMvc.perform(post("/api/v1/admin/sync-leetcode")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotImplemented())
                .andExpect(jsonPath("$.implemented").value(false));
    }

    @Test
    void topperEndpointsFilterByBatchSectionGenderAndSortFullCohortBeforePaging() throws Exception {
        loginAsAdmin();
        TrackingWeek week = trackingWeekRepository.save(new TrackingWeek(LocalDate.parse("2026-10-09")));
        CodingPlatform leetCode = codingPlatformRepository.findByPlatformNameIgnoreCase("LeetCode").orElseThrow();

        // Seed Year 2 (2025-2029), Year 3 (2024-2028), Year 4 (2023-2027) cohorts matching inferAcademicYearFromBatch
        seedStudentScore("24CS001", "Low Female 2028", "CSE", 3, "A", "2024-2028", "Female", week, leetCode, "40.00", 50000L);
        seedStudentScore("24CS002", "Mid Female 2028", "CSE", 3, "A", "2024-2028", "Female", week, leetCode, "70.00", 30000L);
        seedStudentScore("24CS003", "Top Female 2028", "CSE", 3, "A", "2024-2028", "Female", week, leetCode, "95.00", 1000L);
        seedStudentScore("24CS004", "Male Peer 2028", "CSE", 3, "A", "2024-2028", "Male", week, leetCode, "99.00", 500L);
        seedStudentScore("25CS001", "Year 2 Junior", "CSE", 2, "B", "2025-2029", "Female", week, leetCode, "85.00", 8000L);
        seedStudentScore("23CS001", "Year 4 Senior", "CSE", 4, "B", "2023-2027", "Female", week, leetCode, "88.00", 6000L);

        // Full-cohort filter + sortBy=score + size=1 page=0 must return the highest scoring match across all 3 matching rows
        String collegeJson = mockMvc.perform(get("/api/v1/leaderboard/college-toppers")
                        .param("batch", "2024-2028")
                        .param("section", "A")
                        .param("gender", "Female")
                        .param("sortBy", "score")
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode collegePage = objectMapper.readTree(collegeJson);
        assertEquals(3, collegePage.path("totalElements").asLong());
        assertEquals(3, collegePage.path("totalPages").asInt());
        assertEquals("24CS003", collegePage.path("content").get(0).path("rollNo").asText());

        // Year toppers and department toppers honor section/batch/gender/sortBy
        mockMvc.perform(get("/api/v1/leaderboard/year-toppers")
                        .param("academicYear", "3")
                        .param("section", "A")
                        .param("gender", "Female")
                        .param("sortBy", "score")
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].rollNo").value("24CS003"));

        mockMvc.perform(get("/api/v1/leaderboard/department-toppers")
                        .param("dept", "CSE")
                        .param("batch", "2023-2027")
                        .param("section", "B")
                        .param("gender", "Female")
                        .param("sortBy", "score")
                        .param("page", "0")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].rollNo").value("23CS001"));

        // Department-year toppers preserves default Year 4 -> Year 3 -> Year 2 descending progression when sortBy is omitted
        String deptYearDefault = mockMvc.perform(get("/api/v1/leaderboard/department-year-toppers")
                        .param("dept", "CSE")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode defaultRows = objectMapper.readTree(deptYearDefault).path("content");
        assertEquals(6, defaultRows.size());
        assertEquals(4, defaultRows.get(0).path("academicYear").asInt());
        assertEquals(3, defaultRows.get(1).path("academicYear").asInt());
        assertEquals(2, defaultRows.get(2).path("academicYear").asInt());

        // Year toppers also orders Year 4 -> Year 3 -> Year 2 descending
        String yearDefault = mockMvc.perform(get("/api/v1/leaderboard/year-toppers")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode yearRows = objectMapper.readTree(yearDefault).path("content");
        assertEquals(6, yearRows.size());
        assertEquals(4, yearRows.get(0).path("academicYear").asInt());
        assertEquals(3, yearRows.get(1).path("academicYear").asInt());
        assertEquals(2, yearRows.get(2).path("academicYear").asInt());

        // Department-year toppers sorts across all years when sortBy=score
        mockMvc.perform(get("/api/v1/leaderboard/department-year-toppers")
                        .param("dept", "CSE")
                        .param("gender", "Female")
                        .param("sortBy", "score")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.content[0].rollNo").value("24CS003"));
    }

    @Test
    void manualAdminSaveUpdatesWeeklyTablesViewsAndDetailRanks() throws Exception {
        String token = loginAsAdmin();
        trackingWeekRepository.save(new TrackingWeek(LocalDate.parse("2026-10-09")));

        StudentSaveRequest req = new StudentSaveRequest();
        req.setRollNo("24CS777");
        req.setName("Manual Edit Student");
        req.setDepartment("CSE");
        req.setBatch("2024-2028");
        req.setSection("A");
        req.setGender("Female");
        req.setLeetcodeId("lc-manual");
        req.setSolvedTotal(800);
        req.setGlobalRank(1000L);
        req.setContestRating(BigDecimal.valueOf(2100));
        req.setProgramsSolved(250);
        req.setPoints(7500);
        req.setSkillrackRank(100L);
        req.setCodeforcesId("cf-manual");
        req.setCodeforcesSolved(320);
        req.setCodeforcesRating(BigDecimal.valueOf(1750));
        req.setCodeforcesRank(4200L);
        req.setAtcoderId("ac-manual");
        req.setAtcoderSolved(150);
        req.setAtcoderRating(BigDecimal.valueOf(1200));
        req.setAtcoderRank(8900L);
        req.setDigriId("dg-manual");
        req.setDigriScore(BigDecimal.valueOf(85));

        mockMvc.perform(post("/api/v1/admin/students")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        assertEquals(5, weeklyPerformanceRepository.count());
        assertEquals(1, assessmentRepository.count());

        BigDecimal overallScore = jdbcTemplate.queryForObject(
                "SELECT overall_score FROM v_student_overall_scores WHERE register_number = '24CS777'",
                BigDecimal.class
        );
        assertNotNull(overallScore);
        assertEquals(0, overallScore.compareTo(new BigDecimal("88.24")));

        mockMvc.perform(get("/api/v1/students/24CS777"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.platformMetrics.leetcode.normalizedScore").value(99.84))
                .andExpect(jsonPath("$.platformMetrics.leetcode.assessmentScore").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.platformMetrics.skillrack.rating").value(7500))
                .andExpect(jsonPath("$.platformMetrics.skillrack.contestRating").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.platformMetrics.skillrack.assessmentScore").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.platformMetrics.codeforces.globalRank").value(4200))
                .andExpect(jsonPath("$.platformMetrics.codeforces.normalizedScore").value(88.0))
                .andExpect(jsonPath("$.platformMetrics.atcoder.globalRank").value(8900))
                .andExpect(jsonPath("$.platformMetrics.atcoder.normalizedScore").value(68.5))
                .andExpect(jsonPath("$.platformMetrics.digri.assessmentScore").value(85));

        mockMvc.perform(get("/api/v1/leaderboard/college-toppers")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].codeforcesRating").value(1750))
                .andExpect(jsonPath("$.content[0].codeforcesRank").value(4200))
                .andExpect(jsonPath("$.content[0].atcoderRank").value(8900))
                .andExpect(jsonPath("$.content[0].digriScore").value(85))
                .andExpect(jsonPath("$.content[0].lcNormalizedScore").value(99.84));
    }

    @Test
    void deptYearAndYearToppersPreferHigherAcademicYearOnExactRankTies() throws Exception {
        TrackingWeek week = trackingWeekRepository.save(new TrackingWeek(LocalDate.parse("2026-10-09")));
        CodingPlatform leetCode = codingPlatformRepository.findByPlatformNameIgnoreCase("LeetCode").orElseThrow();

        seedStudentScore("25CS010", "Junior Tie", "CSE", 2, "A", "2025-2029", "Male", week, leetCode, "90.00", 5000L);
        seedStudentScore("23CS010", "Senior Tie", "CSE", 4, "A", "2023-2027", "Male", week, leetCode, "90.00", 5000L);
        seedStudentScore("24CS010", "Middle Tie", "CSE", 3, "A", "2024-2028", "Male", week, leetCode, "90.00", 5000L);

        String deptYearJson = mockMvc.perform(get("/api/v1/leaderboard/department-year-toppers")
                        .param("dept", "CSE")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode deptYearRows = objectMapper.readTree(deptYearJson).path("content");
        assertEquals(List.of(4, 3, 2), List.of(
                deptYearRows.get(0).path("academicYear").asInt(),
                deptYearRows.get(1).path("academicYear").asInt(),
                deptYearRows.get(2).path("academicYear").asInt()
        ));

        String yearJson = mockMvc.perform(get("/api/v1/leaderboard/year-toppers")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode yearRows = objectMapper.readTree(yearJson).path("content");
        assertEquals(List.of(4, 3, 2), List.of(
                yearRows.get(0).path("academicYear").asInt(),
                yearRows.get(1).path("academicYear").asInt(),
                yearRows.get(2).path("academicYear").asInt()
        ));
    }

    @Test
    void duplicateWeekUploadsReturnExplicitReplacedWeekFlags() throws Exception {
        String token = loginAsAdmin();
        MockMultipartFile singleFile = new MockMultipartFile(
                "file",
                "codeforces.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                workbook("Codeforces",
                        new String[]{"Register No", "Name", "CF Handle", "Contest Rating", "Problems Solved", "Global Rank"},
                        new Object[][]{{"24CS101", "Dup Tester", "cf-dup", 1500, 220, "#9,500"}})
        );

        mockMvc.perform(multipart("/api/v1/admin/upload")
                        .file(singleFile)
                        .param("weekId", "2026-10-09")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicateWeek").value(false))
                .andExpect(jsonPath("$.replacedExistingWeek").value(false));

        mockMvc.perform(multipart("/api/v1/admin/upload")
                        .file(singleFile)
                        .param("weekId", "2026-10-09")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicateWeek").value(true))
                .andExpect(jsonPath("$.replacedExistingWeek").value(true))
                .andExpect(jsonPath("$.replacedPlatforms[0]").value("Codeforces"));

        MockMultipartFile batchFile = new MockMultipartFile(
                "files",
                "codeforces.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                workbook("Codeforces",
                        new String[]{"Register No", "Name", "CF Handle", "Contest Rating", "Problems Solved", "Global Rank"},
                        new Object[][]{{"24CS101", "Dup Tester", "cf-dup", 1600, 240, "#8,100"}})
        );

        mockMvc.perform(multipart("/api/v1/admin/upload/batch")
                        .file(batchFile)
                        .param("weekId", "2026-10-09")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicateWeek").value(true))
                .andExpect(jsonPath("$.replacedExistingWeek").value(true))
                .andExpect(jsonPath("$.replacedPlatforms[0]").value("Codeforces"))
                .andExpect(jsonPath("$.replacedFiles[0]").value("codeforces.xlsx"));
    }

    @Test
    void frontendEditPayloadDeserializesUpdatesScoreAndRejectsMalformedJsonWith400() throws Exception {
        String token = loginAsAdmin();
        trackingWeekRepository.save(new TrackingWeek(LocalDate.parse("2026-10-09")));

        String frontendPayload = objectMapper.writeValueAsString(Map.ofEntries(
                Map.entry("id", "24CS888"),
                Map.entry("rollNo", "24CS888"),
                Map.entry("name", "Frontend Payload Student"),
                Map.entry("department", "CSE"),
                Map.entry("gender", "Female"),
                Map.entry("batch", "2024\u20132028"),
                Map.entry("academicYear", "3"),
                Map.entry("section", "A"),
                Map.entry("leetcodeId", "lc_frontend"),
                Map.entry("contestRating", 1950),
                Map.entry("globalRank", 1),
                Map.entry("solvedTotal", 800),
                Map.entry("points", 7500),
                Map.entry("programsSolved", 310),
                Map.entry("aptitudeScore", 92),
                Map.entry("skillrackRank", 1),
                Map.entry("codeforcesId", "cf_frontend"),
                Map.entry("codeforcesRating", 1620),
                Map.entry("codeforcesSolved", 210),
                Map.entry("codeforcesRank", 5500),
                Map.entry("digriId", "dg_frontend"),
                Map.entry("digriScore", 90),
                Map.entry("leetcode", Map.of("leetcodeId", "lc_frontend", "contestRating", 1950)),
                Map.entry("pgp", Map.of("points", 7500, "programsSolved", 310))
        ));

        mockMvc.perform(post("/api/v1/admin/students")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(frontendPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/v1/students/24CS888"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batch").value("2024-2028"))
                .andExpect(jsonPath("$.academicYear").value(3))
                .andExpect(jsonPath("$.overallScore").value(93.56))
                .andExpect(jsonPath("$.collegeRank").value(1))
                .andExpect(jsonPath("$.platformMetrics.skillrack.rating").value(7500))
                .andExpect(jsonPath("$.platformMetrics.skillrack.assessmentScore").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.platformMetrics.codeforces.normalizedScore").value(84.25))
                .andExpect(jsonPath("$.platformMetrics.leetcode.normalizedScore").value(100.0));

        // Malformed numeric field must return 400 Bad Request, never 500
        mockMvc.perform(post("/api/v1/admin/students")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rollNo\":\"24CS888\",\"name\":\"Bad\",\"department\":\"CSE\",\"contestRating\":\"not-a-number\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void clearAllRemovesRollingAndArchiveTablesTransactionally() throws Exception {
        String token = loginAsAdmin();
        TrackingWeek week = trackingWeekRepository.save(new TrackingWeek(LocalDate.parse("2026-10-09")));
        CodingPlatform lc = codingPlatformRepository.findByPlatformNameIgnoreCase("LeetCode").orElseThrow();
        CodingPlatform digri = codingPlatformRepository.findByPlatformNameIgnoreCase("Digri").orElseThrow();

        Student student = studentRepository.save(new Student("24CS901", "Clear Target", 2, "CSE", "A", "2024-2028", "Male"));
        PlatformPerformance perf = new PlatformPerformance(student, lc);
        perf.setProblemsSolved(50);
        platformPerformanceRepository.save(perf);

        WeeklyPlatformPerformance weekly = weeklyPerformanceRepository.save(
                new WeeklyPlatformPerformance(student, lc, week, perf, BigDecimal.valueOf(50))
        );
        Assessment assessment = new Assessment(student, digri, "Week 1", LocalDate.parse("2026-10-09"),
                BigDecimal.valueOf(80), BigDecimal.valueOf(80), 1L);
        assessment.setTrackingWeek(week);
        assessmentRepository.save(assessment);

        archivedPerformanceRepository.save(new ArchivedPlatformPerformance(weekly, ZonedDateTime.now()));
        archivedAssessmentRepository.save(new ArchivedAssessment(assessment, ZonedDateTime.now()));

        mockMvc.perform(delete("/api/v1/admin/clear-all")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        assertEquals(0, archivedAssessmentRepository.count());
        assertEquals(0, archivedPerformanceRepository.count());
        assertEquals(0, assessmentRepository.count());
        assertEquals(0, weeklyPerformanceRepository.count());
        assertEquals(0, platformPerformanceRepository.count());
        assertEquals(0, platformAccountRepository.count());
        assertEquals(0, studentRepository.count());
        assertEquals(0, trackingWeekRepository.count());
    }

    @Test
    void weeklyLeaderboardPrefersActiveWeekDigriAndFallsBackToLegacy() throws Exception {
        CodingPlatform digri = codingPlatformRepository.findByPlatformNameIgnoreCase("Digri").orElseThrow();
        CodingPlatform skillRack = codingPlatformRepository.findByPlatformNameIgnoreCase("SkillRack").orElseThrow();
        Student s1 = studentRepository.save(new Student("24CS501", "Weekly Digri Student", 2, "CSE", "A", "2024-2028", "Male"));

        // Seed a legacy SkillRack assessment first
        Assessment legacyRow = new Assessment(s1, skillRack, "Legacy Weekly", LocalDate.parse("2026-09-01"),
                BigDecimal.valueOf(64), BigDecimal.valueOf(4), BigDecimal.valueOf(60), 5L);
        assessmentRepository.save(legacyRow);

        // When no active-week Digri rows exist, fallback shows legacy row (64)
        mockMvc.perform(get("/api/v1/leaderboard/weekly")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].rollNo").value("24CS501"))
                .andExpect(jsonPath("$.content[0].weeklyScore").value(64));

        // Now add two active-week Digri assessments (80 & 90 -> average 85)
        TrackingWeek w1 = trackingWeekRepository.save(new TrackingWeek(LocalDate.parse("2026-10-02")));
        TrackingWeek w2 = trackingWeekRepository.save(new TrackingWeek(LocalDate.parse("2026-10-09")));
        Assessment d1 = new Assessment(s1, digri, "Digri W1", LocalDate.parse("2026-10-02"), BigDecimal.valueOf(80), BigDecimal.valueOf(80), null);
        d1.setTrackingWeek(w1);
        Assessment d2 = new Assessment(s1, digri, "Digri W2", LocalDate.parse("2026-10-09"), BigDecimal.valueOf(90), BigDecimal.valueOf(90), null);
        d2.setTrackingWeek(w2);
        assessmentRepository.saveAll(List.of(d1, d2));

        mockMvc.perform(get("/api/v1/leaderboard/weekly")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].rollNo").value("24CS501"))
                .andExpect(jsonPath("$.content[0].weeklyScore").value(85));
    }

    @Test
    void leaderboardRowDtoPreservesNullCompositeScore() {
        LeaderboardRowDto unscored = new LeaderboardRowDto();
        unscored.setId(1L);
        unscored.setRollNo("24CS999");
        assertNull(unscored.getCompositeScore());

        LeaderboardRowDto scored = new LeaderboardRowDto();
        scored.setId(2L);
        scored.setRollNo("24CS998");
        scored.setOverallScore(new BigDecimal("87.60"));
        assertEquals(87L, scored.getCompositeScore());
    }

    @Test
    void exceptionHandlersReturn400And404And413AndSafe500() throws Exception {
        String token = loginAsAdmin();

        // 400 on invalid weekId date parameter
        MockMultipartFile file = new MockMultipartFile(
                "file", "codeforces.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                workbook("Codeforces",
                        new String[]{"Register No", "Name", "Problems Solved"},
                        new Object[][]{{"24CS101", "Test", 10}})
        );
        mockMvc.perform(multipart("/api/v1/admin/upload-excel")
                        .file(file)
                        .param("weekId", "not-a-date")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // 404 on missing student GET and DELETE
        mockMvc.perform(get("/api/v1/students/DOES_NOT_EXIST"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(delete("/api/v1/admin/students/DOES_NOT_EXIST")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        // 413 on MaxUploadSizeExceededException
        var maxSizeResponse = globalExceptionHandler.handleMaxUploadSize(new MaxUploadSizeExceededException(1024L));
        assertEquals(413, maxSizeResponse.getStatusCode().value());

        // 500 hides internal details
        var genericResponse = globalExceptionHandler.handleGenericException(new RuntimeException("secret internal detail"));
        assertEquals(500, genericResponse.getStatusCode().value());
        assertFalse(String.valueOf(genericResponse.getBody().get("message")).contains("secret internal detail"));
    }

    private String loginAsAdmin() throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", "admin", "password", "test-admin-password"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("token").asText();
    }

    private void seedStudentScore(String rollNo, String name, String dept, int year, String section,
                                  String batch, String gender, TrackingWeek week, CodingPlatform platform,
                                  String normalizedScore, Long globalRank) {
        Student student = studentRepository.save(new Student(rollNo, name, year, dept, section, batch, gender));
        PlatformPerformance perf = new PlatformPerformance(student, platform);
        perf.setProblemsSolved(300);
        perf.setRating(BigDecimal.valueOf(1800));
        perf.setGlobalRank(globalRank);
        platformPerformanceRepository.save(perf);
        weeklyPerformanceRepository.save(
                new WeeklyPlatformPerformance(student, platform, week, perf, new BigDecimal(normalizedScore))
        );
    }

    private CodingPlatform ensurePlatform(String name, double weight) {
        return codingPlatformRepository.findByPlatformNameIgnoreCase(name)
                .orElseGet(() -> codingPlatformRepository.save(
                        new CodingPlatform(name, BigDecimal.valueOf(weight), true)));
    }

    private void seedBand(CodingPlatform platform, String metricKey, String operator, int threshold, int score) {
        scoreBandRepository.save(new PlatformScoreBand(
                platform, metricKey, operator, BigDecimal.valueOf(threshold), BigDecimal.valueOf(score)));
    }

    private void applySchemaViews(String resourcePath) throws IOException {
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
        try (var stream = getClass().getResourceAsStream(resourcePath)) {
            if (stream == null) {
                throw new IllegalStateException("Missing test resource: " + resourcePath);
            }
            String sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            int viewStart = sql.indexOf("DROP VIEW IF EXISTS v_rank_class_toppers CASCADE;");
            if (viewStart < 0) {
                throw new IllegalStateException("View definitions missing from " + resourcePath);
            }
            jdbcTemplate.execute(sql.substring(viewStart));
        }
    }

    private byte[] workbook(String sheetName, String[] headers, Object[][] rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet(sheetName);
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < rows[r].length; c++) {
                    Object v = rows[r][c];
                    if (v instanceof Number num) {
                        row.createCell(c).setCellValue(num.doubleValue());
                    } else if (v != null) {
                        row.createCell(c).setCellValue(v.toString());
                    }
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}

package com.sece.leaderboard.leaderboard;

import com.sece.leaderboard.entity.*;
import com.sece.leaderboard.repository.*;
import com.sece.leaderboard.service.LeaderboardService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeaderboardPaginationTest {

    @Mock private RankCollegeTopperRepository rankCollegeTopperRepository;
    @Mock private RankYearTopperRepository rankYearTopperRepository;
    @Mock private RankDepartmentTopperRepository rankDepartmentTopperRepository;
    @Mock private RankDepartmentYearTopperRepository rankDepartmentYearTopperRepository;
    @Mock private RankClassTopperRepository rankClassTopperRepository;
    @Mock private StudentOverallScoreRepository studentOverallScoreRepository;
    @Mock private StudentRepository studentRepository;
    @Mock private PlatformPerformanceRepository platformPerformanceRepository;
    @Mock private PlatformAccountRepository platformAccountRepository;
    @Mock private AssessmentRepository assessmentRepository;

    private LeaderboardService service;

    @BeforeEach
    void setUp() {
        service = new LeaderboardService(
                rankCollegeTopperRepository,
                rankYearTopperRepository,
                rankDepartmentTopperRepository,
                rankDepartmentYearTopperRepository,
                rankClassTopperRepository,
                studentOverallScoreRepository,
                studentRepository,
                platformPerformanceRepository,
                platformAccountRepository,
                assessmentRepository
        );
    }

    @Test
    void leetcodeReturnsOnlyRequestedPageWithGlobalRankOrderAndSequentialRanks() {
        List<Student> students = students();
        stubMetricLookups();
        when(studentRepository.findAll()).thenReturn(students);
        when(platformPerformanceRepository.findByStudentIdIn(anyCollection())).thenReturn(List.of(
                performance(students.get(0), "LeetCode", 5L),
                performance(students.get(1), "LeetCode", 2L),
                performance(students.get(2), "LeetCode", null)
        ));
        when(assessmentRepository.findByStudentIdInOrderByAssessmentDateDescIdDesc(anyCollection()))
                .thenReturn(List.of());

        Page<com.sece.leaderboard.dto.LeaderboardRowDto> firstPage = service.getLeaderboardPage(
                "leetcode", "CSE", 3, "A", "2024-2028", "Female", "",
                "global_rank", PageRequest.of(0, 2)
        );
        Page<com.sece.leaderboard.dto.LeaderboardRowDto> secondPage = service.getLeaderboardPage(
                "leetcode", "CSE", 3, "A", "2024-2028", "Female", "",
                "global_rank", PageRequest.of(1, 2)
        );

        assertEquals(3, firstPage.getTotalElements());
        assertEquals(List.of("24CS002", "24CS001"), firstPage.getContent().stream()
                .map(com.sece.leaderboard.dto.LeaderboardRowDto::getRollNo).toList());
        assertEquals(List.of(1L, 2L), firstPage.getContent().stream()
                .map(com.sece.leaderboard.dto.LeaderboardRowDto::getRank).toList());
        assertEquals(List.of("24CS003"), secondPage.getContent().stream()
                .map(com.sece.leaderboard.dto.LeaderboardRowDto::getRollNo).toList());
        assertEquals(3L, secondPage.getContent().get(0).getRank());
    }

    @Test
    void skillrackReturnsRequestedPageInGlobalRankOrder() {
        List<Student> students = students();
        stubMetricLookups();
        when(studentRepository.findAll()).thenReturn(students);
        when(platformPerformanceRepository.findByStudentIdIn(anyCollection())).thenReturn(List.of(
                performance(students.get(0), "SkillRack", 30L),
                performance(students.get(1), "SkillRack", 10L),
                performance(students.get(2), "SkillRack", null)
        ));
        when(assessmentRepository.findByStudentIdInOrderByAssessmentDateDescIdDesc(anyCollection()))
                .thenReturn(List.of());

        Page<com.sece.leaderboard.dto.LeaderboardRowDto> page = service.getLeaderboardPage(
                "pgp", "CSE", 3, "A", "2024-2028", "Female", "",
                "pgp_rank", PageRequest.of(0, 2)
        );

        assertEquals(3, page.getTotalElements());
        assertEquals(List.of("24CS002", "24CS001"), page.getContent().stream()
                .map(com.sece.leaderboard.dto.LeaderboardRowDto::getRollNo).toList());
        assertEquals(List.of(1L, 2L), page.getContent().stream()
                .map(com.sece.leaderboard.dto.LeaderboardRowDto::getRank).toList());
    }

    @Test
    void weeklyReturnsHighestAssessmentScoresFirstAcrossPages() {
        List<Student> students = students();
        stubMetricLookups();
        when(studentRepository.findAll()).thenReturn(students);
        when(platformPerformanceRepository.findByStudentIdIn(anyCollection())).thenReturn(List.of());
        when(assessmentRepository.findByStudentIdInOrderByAssessmentDateDescIdDesc(anyCollection()))
                .thenReturn(List.of(
                        assessment(students.get(0), 80, 3),
                        assessment(students.get(1), 99, 1),
                        assessment(students.get(2), 90, 2)
                ));

        Page<com.sece.leaderboard.dto.LeaderboardRowDto> firstPage = service.getLeaderboardPage(
                "weekly", "CSE", 3, "A", "2024-2028", "Female", "",
                "weekly_rank", PageRequest.of(0, 2)
        );
        Page<com.sece.leaderboard.dto.LeaderboardRowDto> secondPage = service.getLeaderboardPage(
                "weekly", "CSE", 3, "A", "2024-2028", "Female", "",
                "weekly_rank", PageRequest.of(1, 2)
        );

        assertEquals(List.of("24CS002", "24CS003"), firstPage.getContent().stream()
                .map(com.sece.leaderboard.dto.LeaderboardRowDto::getRollNo).toList());
        assertEquals(List.of(1L, 2L), firstPage.getContent().stream()
                .map(com.sece.leaderboard.dto.LeaderboardRowDto::getRank).toList());
        assertEquals("24CS001", secondPage.getContent().get(0).getRollNo());
        assertEquals(3L, secondPage.getContent().get(0).getRank());
    }

    @Test
    void departmentYearPageableSortUsesAcademicYearAfterRank() {
        when(rankDepartmentYearTopperRepository.findAll(
                ArgumentMatchers.<Specification<RankDepartmentYearTopper>>any(), any(Pageable.class)
        )).thenReturn(Page.empty());

        service.getDepartmentYearToppers("All", null, "", PageRequest.of(0, 50));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(rankDepartmentYearTopperRepository).findAll(
                ArgumentMatchers.<Specification<RankDepartmentYearTopper>>any(), pageable.capture()
        );
        assertEquals(List.of("rank", "academicYear", "overallScore", "lcGlobalRank", "srPoints", "registerNumber"),
                pageable.getValue().getSort().stream().map(Sort.Order::getProperty).toList());
        assertEquals(Sort.Direction.DESC,
                pageable.getValue().getSort().getOrderFor("academicYear").getDirection());
    }

    private static List<Student> students() {
        return List.of(
                student(1L, "24CS001", "CSE"),
                student(2L, "24CS002", "CSE"),
                student(3L, "24CS003", "CSE"),
                student(4L, "24EC001", "ECE")
        );
    }

    private static Student student(long id, String registerNumber, String department) {
        Student student = new Student(registerNumber, "Student " + registerNumber, 3, department, "A", "2024-2028", "Female");
        student.setId(id);
        return student;
    }

    private static PlatformPerformance performance(Student student, String platformName, Long globalRank) {
        CodingPlatform platform = new CodingPlatform(platformName, BigDecimal.TEN, true);
        platform.setId(platformName.equals("LeetCode") ? 1 : 2);
        PlatformPerformance performance = new PlatformPerformance(student, platform);
        performance.setGlobalRank(globalRank);
        performance.setProblemsSolved(10);
        performance.setRating(BigDecimal.valueOf(500));
        return performance;
    }

    private static Assessment assessment(Student student, int score, long rank) {
        CodingPlatform platform = new CodingPlatform("Digri", BigDecimal.TEN, true);
        platform.setId(3);
        return new Assessment(
                student, platform, "Weekly Test", LocalDate.of(2026, 11, 25),
                BigDecimal.valueOf(score), BigDecimal.valueOf(score), BigDecimal.valueOf(50), rank
        );
    }

    private void stubMetricLookups() {
        when(platformAccountRepository.findByStudentIdIn(anyCollection())).thenReturn(List.of());
        when(studentOverallScoreRepository.findAllById(any())).thenReturn(List.of());
    }
}

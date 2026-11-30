package com.sece.leaderboard.controller;

import com.sece.leaderboard.dto.BatchUploadResponseDto;
import com.sece.leaderboard.dto.StudentSaveRequest;
import com.sece.leaderboard.dto.UploadResponseDto;
import com.sece.leaderboard.entity.Assessment;
import com.sece.leaderboard.entity.CodingPlatform;
import com.sece.leaderboard.entity.PlatformAccount;
import com.sece.leaderboard.entity.PlatformPerformance;
import com.sece.leaderboard.entity.Student;
import com.sece.leaderboard.entity.TrackingWeek;
import com.sece.leaderboard.exception.BatchUploadException;
import com.sece.leaderboard.repository.ArchivedAssessmentRepository;
import com.sece.leaderboard.repository.ArchivedPlatformPerformanceRepository;
import com.sece.leaderboard.repository.AssessmentRepository;
import com.sece.leaderboard.repository.CodingPlatformRepository;
import com.sece.leaderboard.repository.PlatformAccountRepository;
import com.sece.leaderboard.repository.PlatformPerformanceRepository;
import com.sece.leaderboard.repository.StudentRepository;
import com.sece.leaderboard.repository.TrackingWeekRepository;
import com.sece.leaderboard.repository.WeeklyPlatformPerformanceRepository;
import com.sece.leaderboard.service.ExcelImportService;
import com.sece.leaderboard.service.LeaderboardService;
import com.sece.leaderboard.service.LeetCodeSyncService;
import com.sece.leaderboard.service.WeekTrackingService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final ExcelImportService excelImportService;
    private final LeetCodeSyncService leetCodeSyncService;
    private final StudentRepository studentRepository;
    private final CodingPlatformRepository codingPlatformRepository;
    private final PlatformAccountRepository platformAccountRepository;
    private final PlatformPerformanceRepository platformPerformanceRepository;
    private final WeeklyPlatformPerformanceRepository weeklyPerformanceRepository;
    private final TrackingWeekRepository trackingWeekRepository;
    private final AssessmentRepository assessmentRepository;
    private final ArchivedPlatformPerformanceRepository archivedPerformanceRepository;
    private final ArchivedAssessmentRepository archivedAssessmentRepository;
    private final WeekTrackingService weekTrackingService;

    public AdminController(ExcelImportService excelImportService,
                           LeetCodeSyncService leetCodeSyncService,
                           StudentRepository studentRepository,
                           CodingPlatformRepository codingPlatformRepository,
                           PlatformAccountRepository platformAccountRepository,
                           PlatformPerformanceRepository platformPerformanceRepository,
                           WeeklyPlatformPerformanceRepository weeklyPerformanceRepository,
                           TrackingWeekRepository trackingWeekRepository,
                           AssessmentRepository assessmentRepository,
                           ArchivedPlatformPerformanceRepository archivedPerformanceRepository,
                           ArchivedAssessmentRepository archivedAssessmentRepository,
                           WeekTrackingService weekTrackingService) {
        this.excelImportService = excelImportService;
        this.leetCodeSyncService = leetCodeSyncService;
        this.studentRepository = studentRepository;
        this.codingPlatformRepository = codingPlatformRepository;
        this.platformAccountRepository = platformAccountRepository;
        this.platformPerformanceRepository = platformPerformanceRepository;
        this.weeklyPerformanceRepository = weeklyPerformanceRepository;
        this.trackingWeekRepository = trackingWeekRepository;
        this.assessmentRepository = assessmentRepository;
        this.archivedPerformanceRepository = archivedPerformanceRepository;
        this.archivedAssessmentRepository = archivedAssessmentRepository;
        this.weekTrackingService = weekTrackingService;
    }

    @PostMapping({"/upload", "/upload-excel"})
    public ResponseEntity<UploadResponseDto> uploadExcelReport(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "weekId", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekId) {
        UploadResponseDto response = excelImportService.importExcelFile(file, weekId != null ? weekId : LocalDate.now());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/upload/batch")
    public ResponseEntity<?> uploadExcelBatch(
            @RequestParam("files") MultipartFile[] files,
            @RequestParam(value = "weekId", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekId,
            @RequestParam(value = "platforms", required = false) List<String> platforms) {
        try {
            BatchUploadResponseDto response = excelImportService.importBatch(
                    files, weekId != null ? weekId : LocalDate.now(), platforms
            );
            return ResponseEntity.ok(response);
        } catch (BatchUploadException exception) {
            Map<String, Object> response = new HashMap<>();
            response.put("message", exception.getMessage());
            response.put("batch", exception.getResponse());
            return ResponseEntity.badRequest().body(response);
        }
    }

    @PostMapping("/sync-leetcode")
    public ResponseEntity<Map<String, Object>> triggerLeetCodeSync() {
        leetCodeSyncService.syncAllLeetcodeProfiles();
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).body(Map.of(
                "implemented", false,
                "message", "LeetCode profile sync is not yet implemented; scheduled for Phase 2 refactoring."
        ));
    }

    @Transactional
    @PostMapping("/students")
    public ResponseEntity<Map<String, Object>> saveOrUpdateStudent(@Valid @RequestBody StudentSaveRequest request) {
        String regNo = request.getRollNo().trim().toUpperCase();
        Integer inferredYear = LeaderboardService.inferAcademicYearFromBatch(request.getBatch());
        int academicYear = (request.getAcademicYear() != null && request.getAcademicYear() >= 1 && request.getAcademicYear() <= 4)
                ? request.getAcademicYear()
                : (inferredYear != null ? inferredYear : 3);

        Student student = studentRepository.findByRegisterNumberIgnoreCase(regNo)
                .orElse(new Student(regNo, request.getName().trim(), academicYear, request.getDepartment().trim(),
                        request.getSection(), request.getBatch(), request.getGender()));

        student.setName(request.getName().trim());
        student.setDepartment(request.getDepartment().trim());
        if (request.getBatch() != null && !request.getBatch().isBlank()) {
            student.setBatch(request.getBatch().trim());
        }
        if (request.getSection() != null) {
            student.setSection(request.getSection().trim());
        }
        student.setAcademicYear(academicYear);
        if (request.getGender() != null && !request.getGender().isBlank()) {
            student.setGender(request.getGender().trim());
        }
        student = studentRepository.save(student);

        TrackingWeek activeWeek = trackingWeekRepository.findTopByActiveTrueOrderByWeekDateDesc()
                .orElseGet(() -> weekTrackingService.beginWeek(LocalDate.now()));
        ZonedDateTime now = ZonedDateTime.now();

        // Update LeetCode platform performance & weekly CT row if provided
        if (hasText(request.getLeetcodeId())
                || request.getContestRating() != null || request.getSolvedTotal() != null || request.getGlobalRank() != null) {
            CodingPlatform lcPlatform = getOrCreatePlatform("LeetCode", 30.00);
            upsertPlatformAccount(student, lcPlatform, request.getLeetcodeId());

            PlatformPerformance lcPerf = getOrCreatePerformance(student, lcPlatform);
            if (request.getSolvedTotal() != null) lcPerf.setProblemsSolved(request.getSolvedTotal());
            if (request.getContestRating() != null) {
                lcPerf.setContestRating(request.getContestRating());
                lcPerf.setRating(request.getContestRating());
            }
            if (request.getGlobalRank() != null) {
                lcPerf.setGlobalRank(request.getGlobalRank() > 0 ? request.getGlobalRank() : null);
            }
            lcPerf.setUpdatedAt(now);
            platformPerformanceRepository.save(lcPerf);
            weekTrackingService.saveWeeklyPerformance(activeWeek, student, lcPlatform, lcPerf);
        }

        // Update SkillRack platform performance & weekly CT row if provided
        if (request.getProgramsSolved() != null || request.getPoints() != null
                || request.getSkillrackRank() != null || request.getAptitudeScore() != null) {
            CodingPlatform srPlatform = getOrCreatePlatform("SkillRack", 10.00);
            PlatformPerformance srPerf = getOrCreatePerformance(student, srPlatform);
            if (request.getProgramsSolved() != null) srPerf.setProblemsSolved(request.getProgramsSolved());
            if (request.getPoints() != null) srPerf.setRating(BigDecimal.valueOf(request.getPoints()));
            if (request.getAptitudeScore() != null) srPerf.setAssessmentScore(BigDecimal.valueOf(request.getAptitudeScore()));
            if (request.getSkillrackRank() != null) {
                srPerf.setGlobalRank(request.getSkillrackRank() > 0 ? request.getSkillrackRank() : null);
            }
            srPerf.setUpdatedAt(now);
            platformPerformanceRepository.save(srPerf);
            weekTrackingService.saveWeeklyPerformance(activeWeek, student, srPlatform, srPerf);
        }

        // Update AtCoder platform performance & weekly row if provided
        if (hasText(request.getAtcoderId()) || request.getAtcoderRating() != null
                || request.getAtcoderSolved() != null || request.getAtcoderRank() != null) {
            CodingPlatform acPlatform = getOrCreatePlatform("AtCoder", 20.00);
            upsertPlatformAccount(student, acPlatform, request.getAtcoderId());

            PlatformPerformance acPerf = getOrCreatePerformance(student, acPlatform);
            if (request.getAtcoderSolved() != null) acPerf.setProblemsSolved(request.getAtcoderSolved());
            if (request.getAtcoderRating() != null) {
                acPerf.setRating(request.getAtcoderRating());
                acPerf.setContestRating(request.getAtcoderRating());
            }
            if (request.getAtcoderRank() != null) {
                acPerf.setGlobalRank(request.getAtcoderRank() > 0 ? request.getAtcoderRank() : null);
            }
            acPerf.setUpdatedAt(now);
            platformPerformanceRepository.save(acPerf);
            weekTrackingService.saveWeeklyPerformance(activeWeek, student, acPlatform, acPerf);
        }

        // Update Codeforces platform performance & weekly row if provided
        if (hasText(request.getCodeforcesId()) || request.getCodeforcesRating() != null
                || request.getCodeforcesSolved() != null || request.getCodeforcesRank() != null) {
            CodingPlatform cfPlatform = getOrCreatePlatform("Codeforces", 20.00);
            upsertPlatformAccount(student, cfPlatform, request.getCodeforcesId());

            PlatformPerformance cfPerf = getOrCreatePerformance(student, cfPlatform);
            if (request.getCodeforcesSolved() != null) cfPerf.setProblemsSolved(request.getCodeforcesSolved());
            if (request.getCodeforcesRating() != null) {
                cfPerf.setRating(request.getCodeforcesRating());
                cfPerf.setContestRating(request.getCodeforcesRating());
            }
            if (request.getCodeforcesRank() != null) {
                cfPerf.setGlobalRank(request.getCodeforcesRank() > 0 ? request.getCodeforcesRank() : null);
            }
            cfPerf.setUpdatedAt(now);
            platformPerformanceRepository.save(cfPerf);
            weekTrackingService.saveWeeklyPerformance(activeWeek, student, cfPlatform, cfPerf);
        }

        // Update Digri platform performance, weekly row, and active-week assessment if provided
        if (hasText(request.getDigriId()) || request.getDigriScore() != null || request.getDigriSolved() != null) {
            if (request.getDigriScore() != null
                    && (request.getDigriScore().compareTo(BigDecimal.ZERO) < 0
                    || request.getDigriScore().compareTo(BigDecimal.valueOf(100)) > 0)) {
                throw new IllegalArgumentException("Digri assessment marks must be between 0 and 100.");
            }
            CodingPlatform digriPlatform = getOrCreatePlatform("Digri", 20.00);
            upsertPlatformAccount(student, digriPlatform, request.getDigriId());

            PlatformPerformance digriPerf = getOrCreatePerformance(student, digriPlatform);
            if (request.getDigriSolved() != null) digriPerf.setProblemsSolved(request.getDigriSolved());
            if (request.getDigriScore() != null) {
                digriPerf.setAssessmentScore(request.getDigriScore());
                assessmentRepository.deleteByStudentIdAndTrackingWeekWeekIdAndPlatformId(
                        student.getId(), activeWeek.getWeekId(), digriPlatform.getId()
                );
                Assessment assessment = new Assessment(
                        student,
                        digriPlatform,
                        "Manual Digri Assessment",
                        activeWeek.getWeekDate(),
                        request.getDigriScore(),
                        null,
                        null,
                        null
                );
                assessment.setTrackingWeek(activeWeek);
                assessmentRepository.save(assessment);
            }
            digriPerf.setUpdatedAt(now);
            platformPerformanceRepository.save(digriPerf);
            weekTrackingService.saveWeeklyPerformance(activeWeek, student, digriPlatform, digriPerf);
        }

        return ResponseEntity.ok(Map.of("success", true, "message", "Student record and platform performance saved successfully"));
    }

    @DeleteMapping("/students/{rollNo}")
    public ResponseEntity<Map<String, Object>> deleteStudent(@PathVariable String rollNo) {
        Student student = studentRepository.findByRegisterNumberIgnoreCase(rollNo.trim())
                .orElseThrow(() -> new NoSuchElementException("Student not found with roll no: " + rollNo));
        studentRepository.delete(student);
        return ResponseEntity.ok(Map.of("success", true, "message", "Student record deleted successfully"));
    }

    @Transactional
    @DeleteMapping("/clear-all")
    public ResponseEntity<Map<String, Object>> clearAllData() {
        archivedAssessmentRepository.deleteAllInBatch();
        archivedPerformanceRepository.deleteAllInBatch();
        assessmentRepository.deleteAllInBatch();
        weeklyPerformanceRepository.deleteAllInBatch();
        platformPerformanceRepository.deleteAllInBatch();
        platformAccountRepository.deleteAllInBatch();
        studentRepository.deleteAllInBatch();
        trackingWeekRepository.deleteAllInBatch();
        return ResponseEntity.ok(Map.of("success", true, "message", "All student records and scores cleared successfully"));
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private CodingPlatform getOrCreatePlatform(String name, double defaultWeight) {
        return codingPlatformRepository.findByPlatformNameIgnoreCase(name)
                .orElseGet(() -> codingPlatformRepository.save(
                        new CodingPlatform(name, BigDecimal.valueOf(defaultWeight), true)
                ));
    }

    private void upsertPlatformAccount(Student student, CodingPlatform platform, String username) {
        if (!hasText(username)) {
            return;
        }
        PlatformAccount account = platformAccountRepository
                .findByStudentIdAndPlatformId(student.getId(), platform.getId())
                .orElse(new PlatformAccount(student, platform, username.trim()));
        account.setPlatformUsername(username.trim());
        platformAccountRepository.save(account);
    }

    private PlatformPerformance getOrCreatePerformance(Student student, CodingPlatform platform) {
        return platformPerformanceRepository
                .findByStudentIdAndPlatformId(student.getId(), platform.getId())
                .orElse(new PlatformPerformance(student, platform));
    }
}

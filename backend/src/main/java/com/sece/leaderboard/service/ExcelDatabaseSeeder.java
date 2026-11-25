package com.sece.leaderboard.service;

import com.sece.leaderboard.dto.UploadResponseDto;
import com.sece.leaderboard.repository.AssessmentRepository;
import com.sece.leaderboard.repository.PlatformAccountRepository;
import com.sece.leaderboard.repository.PlatformPerformanceRepository;
import com.sece.leaderboard.repository.StudentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@Service
public class ExcelDatabaseSeeder {

    private static final Logger log = LoggerFactory.getLogger(ExcelDatabaseSeeder.class);
    private static final List<String> SOURCE_FILES = List.of(
            "Batch (2024-2028) PGP Report.xlsx",
            "CandidateRankingDetails.xlsx",
            "Leetcode Report as on 11_9_26.xlsx"
    );

    private final ExcelImportService excelImportService;
    private final StudentRepository studentRepository;
    private final PlatformAccountRepository platformAccountRepository;
    private final PlatformPerformanceRepository platformPerformanceRepository;
    private final AssessmentRepository assessmentRepository;
    private final Path sourceDirectory;

    public ExcelDatabaseSeeder(
            ExcelImportService excelImportService,
            StudentRepository studentRepository,
            PlatformAccountRepository platformAccountRepository,
            PlatformPerformanceRepository platformPerformanceRepository,
            AssessmentRepository assessmentRepository,
            @Value("${app.seed.source-directory:..}") String sourceDirectory
    ) {
        this.excelImportService = excelImportService;
        this.studentRepository = studentRepository;
        this.platformAccountRepository = platformAccountRepository;
        this.platformPerformanceRepository = platformPerformanceRepository;
        this.assessmentRepository = assessmentRepository;
        this.sourceDirectory = Path.of(sourceDirectory).toAbsolutePath().normalize();
    }

    @Transactional
    public void seed() {
        List<Path> files = resolveSourceFiles();
        ensureDatabaseIsEmpty();

        for (Path file : files) {
            UploadResponseDto response;
            try (InputStream inputStream = Files.newInputStream(file)) {
                response = excelImportService.importExcelFile(inputStream);
            } catch (IOException e) {
                throw new IllegalStateException("Unable to read seed workbook: " + file, e);
            }

            if (response == null
                    || !response.isSuccess()
                    || response.getTotalRowsProcessed() == 0
                    || (response.getFailedRows() != null && !response.getFailedRows().isEmpty())) {
                String message = response == null ? "No import result was returned" : response.getMessage();
                throw new IllegalStateException("Seeding failed for " + file.getFileName() + ": " + message);
            }

            log.info("Seeded {} rows from {}", response.getTotalRowsProcessed(), file.getFileName());
            if (response.getWarnings() != null && !response.getWarnings().isEmpty()) {
                log.warn("Workbook {} had skipped sheets: {}", file.getFileName(), response.getWarnings());
            }
        }
    }

    private List<Path> resolveSourceFiles() {
        List<Path> files = SOURCE_FILES.stream().map(sourceDirectory::resolve).toList();
        List<Path> missingFiles = files.stream()
                .filter(file -> !Files.isRegularFile(file) || !Files.isReadable(file))
                .toList();
        if (!missingFiles.isEmpty()) {
            throw new IllegalStateException("Seed workbooks are missing or unreadable: " + missingFiles);
        }
        return files;
    }

    private void ensureDatabaseIsEmpty() {
        if (studentRepository.count() > 0
                || platformAccountRepository.count() > 0
                || platformPerformanceRepository.count() > 0
                || assessmentRepository.count() > 0) {
            throw new IllegalStateException(
                    "Seeding is limited to an empty dataset to prevent duplicate assessments; "
                            + "students, accounts, performance, or assessments already exist."
            );
        }
    }
}

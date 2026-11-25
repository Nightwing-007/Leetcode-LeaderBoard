package com.sece.leaderboard.service;

import com.sece.leaderboard.dto.UploadResponseDto;
import com.sece.leaderboard.repository.AssessmentRepository;
import com.sece.leaderboard.repository.PlatformAccountRepository;
import com.sece.leaderboard.repository.PlatformPerformanceRepository;
import com.sece.leaderboard.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExcelDatabaseSeederTest {

    private static final List<String> SOURCE_FILES = List.of(
            "Batch (2024-2028) PGP Report.xlsx",
            "CandidateRankingDetails.xlsx",
            "Leetcode Report as on 11_9_26.xlsx"
    );

    @TempDir
    Path sourceDirectory;

    private final RecordingExcelImportService excelImportService = new RecordingExcelImportService();
    private final AtomicLong studentCount = new AtomicLong();
    private ExcelDatabaseSeeder seeder;

    @BeforeEach
    void setUp() throws Exception {
        for (String fileName : SOURCE_FILES) {
            Files.createFile(sourceDirectory.resolve(fileName));
        }

        seeder = new ExcelDatabaseSeeder(
                excelImportService,
                repository(StudentRepository.class, studentCount),
                repository(PlatformAccountRepository.class, new AtomicLong()),
                repository(PlatformPerformanceRepository.class, new AtomicLong()),
                repository(AssessmentRepository.class, new AtomicLong()),
                sourceDirectory.toString()
        );
    }

    @Test
    void importsEveryConfiguredWorkbook() throws Exception {
        seeder.seed();

        assertEquals(SOURCE_FILES.size(), excelImportService.getImportCount());
    }

    @Test
    void refusesToSeedWhenStudentDataAlreadyExists() {
        studentCount.set(1);

        assertThrows(IllegalStateException.class, seeder::seed);
        assertEquals(0, excelImportService.getImportCount());
    }

    private static <T> T repository(Class<T> repositoryType, AtomicLong count) {
        return repositoryType.cast(Proxy.newProxyInstance(
                repositoryType.getClassLoader(),
                new Class<?>[]{repositoryType},
                (proxy, method, args) -> {
                    if (method.getName().equals("count")) return count.get();
                    if (method.getReturnType() == long.class) return 0L;
                    if (method.getReturnType() == int.class) return 0;
                    if (method.getReturnType() == boolean.class) return false;
                    if (method.getReturnType() == Optional.class) return Optional.empty();
                    if (method.getReturnType() == List.class) return List.of();
                    return null;
                }
        ));
    }

    private static class RecordingExcelImportService extends ExcelImportService {
        private int importCount;

        RecordingExcelImportService() {
            super(null, null, null, null, null);
        }

        @Override
        public UploadResponseDto importExcelFile(InputStream inputStream) {
            importCount++;
            return new UploadResponseDto(true, "Imported", 1, 1, 0, 1, "test", List.of(), List.of());
        }

        int getImportCount() {
            return importCount;
        }
    }
}

package com.sece.leaderboard.service;

import com.sece.leaderboard.dto.UploadResponseDto;
import com.sece.leaderboard.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExcelDatabaseSeederTest {

    private static final List<String> FOLDERS = List.of(
            "score - 09.10.2026",
            "score - 16.10.2026",
            "score - 24.10.2026",
            "score - 30.10.2026"
    );

    @TempDir
    Path sourceDirectory;

    private final RecordingExcelImportService excelImportService = new RecordingExcelImportService();
    private final AtomicLong studentCount = new AtomicLong();
    private ExcelDatabaseSeeder seeder;

    @BeforeEach
    void setUp() throws Exception {
        for (String folder : FOLDERS) {
            Path snapshot = Files.createDirectory(sourceDirectory.resolve(folder));
            Files.createFile(snapshot.resolve("weekly Leetcode report.xlsx"));
            Files.createFile(snapshot.resolve("Batch PGP Report.xlsx"));
            if (folder.equals("score - 09.10.2026")) {
                Files.createFile(snapshot.resolve("Second Batch PGP Report.xlsx"));
            }
        }

        seeder = new ExcelDatabaseSeeder(
                excelImportService,
                repository(StudentRepository.class, studentCount),
                repository(PlatformAccountRepository.class, new AtomicLong()),
                repository(PlatformPerformanceRepository.class, new AtomicLong()),
                repository(AssessmentRepository.class, new AtomicLong()),
                repository(TrackingWeekRepository.class, new AtomicLong()),
                repository(WeeklyPlatformPerformanceRepository.class, new AtomicLong()),
                sourceDirectory.toString()
        );
    }

    @Test
    void discoversAndImportsAllFourSnapshotsInChronologicalOrder() {
        seeder.seed();

        assertEquals(9, excelImportService.imports.size());
        assertEquals(
                List.of(
                        LocalDate.parse("2026-10-09"), LocalDate.parse("2026-10-09"),
                        LocalDate.parse("2026-10-09"),
                        LocalDate.parse("2026-10-16"), LocalDate.parse("2026-10-16"),
                        LocalDate.parse("2026-10-24"), LocalDate.parse("2026-10-24"),
                        LocalDate.parse("2026-10-30"), LocalDate.parse("2026-10-30")
                ),
                excelImportService.imports.stream().map(RecordedImport::weekDate).toList()
        );
        assertEquals(
                List.of(Set.of(), Set.of("PGP Report"), Set.of("PGP Report"), Set.of(), Set.of("PGP Report"),
                        Set.of(), Set.of("PGP Report"), Set.of(), Set.of("PGP Report")),
                excelImportService.imports.stream().map(RecordedImport::includedSheets).toList()
        );
        assertEquals(
                List.of(true, true, false, true, true, true, true, true, true),
                excelImportService.imports.stream().map(RecordedImport::replaceExistingWeekData).toList()
        );
    }

    @Test
    void refusesToSeedWhenStudentDataAlreadyExists() {
        studentCount.set(1);

        assertThrows(IllegalStateException.class, seeder::seed);
        assertEquals(0, excelImportService.imports.size());
    }

    @Test
    void discoversAllFivePlatformsInSnapshotFolder(@TempDir Path fivePlatformDir) throws Exception {
        Path snapshot = Files.createDirectory(fivePlatformDir.resolve("score - 30.10.2026"));
        Files.createFile(snapshot.resolve("Digri Assessment Report.xlsx"));
        Files.createFile(snapshot.resolve("AtCoder Report.xlsx"));
        Files.createFile(snapshot.resolve("Codeforces Report.xlsx"));
        Files.createFile(snapshot.resolve("SkillRack Report.xlsx"));
        Files.createFile(snapshot.resolve("LeetCode Report.xlsx"));

        RecordingExcelImportService recorder = new RecordingExcelImportService();
        ExcelDatabaseSeeder fivePlatformSeeder = new ExcelDatabaseSeeder(
                recorder,
                repository(StudentRepository.class, new AtomicLong()),
                repository(PlatformAccountRepository.class, new AtomicLong()),
                repository(PlatformPerformanceRepository.class, new AtomicLong()),
                repository(AssessmentRepository.class, new AtomicLong()),
                repository(TrackingWeekRepository.class, new AtomicLong()),
                repository(WeeklyPlatformPerformanceRepository.class, new AtomicLong()),
                fivePlatformDir.toString()
        );

        fivePlatformSeeder.seed();

        assertEquals(5, recorder.imports.size());
        assertEquals(
                List.of(Set.of(), Set.of(), Set.of(), Set.of(), Set.of()),
                recorder.imports.stream().map(RecordedImport::includedSheets).toList()
        );
        assertEquals(
                List.of(true, true, true, true, true),
                recorder.imports.stream().map(RecordedImport::replaceExistingWeekData).toList()
        );
    }

    @Test
    void clearAndSeedReplacesExistingData() {
        studentCount.set(5);

        seeder.clearAndSeed();

        assertEquals(9, excelImportService.imports.size());
    }

    @Test
    void seedRunnerIsNotRegisteredWhenProdProfileIsActive() {
        ApplicationContextRunner contextRunner = new ApplicationContextRunner()
                .withBean(ExcelDatabaseSeeder.class, () -> seeder)
                .withUserConfiguration(ExcelSeedRunner.class);

        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "app.seed.enabled=true",
                        "app.seed.clear-before-seed=true"
                )
                .run(context -> assertThat(context).doesNotHaveBean(ExcelSeedRunner.class));

        contextRunner
                .withPropertyValues(
                        "app.seed.enabled=true",
                        "app.seed.clear-before-seed=true"
                )
                .run(context -> assertThat(context).hasSingleBean(ExcelSeedRunner.class));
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
        private final List<RecordedImport> imports = new ArrayList<>();

        RecordingExcelImportService() {
            super(null, null, null, null, null);
        }

        @Override
        public UploadResponseDto importSeedWorkbook(InputStream inputStream, LocalDate weekDate,
                                                    Set<String> includedSheets, boolean replaceExistingWeekData,
                                                    ExcelSeedContext seedContext) {
            imports.add(new RecordedImport(weekDate, includedSheets, replaceExistingWeekData));
            return new UploadResponseDto(true, "Imported", 1, 1, 0, 1, "test", List.of(), List.of());
        }
    }

    private record RecordedImport(LocalDate weekDate, Set<String> includedSheets, boolean replaceExistingWeekData) {}
}

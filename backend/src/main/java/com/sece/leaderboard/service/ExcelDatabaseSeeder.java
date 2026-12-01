package com.sece.leaderboard.service;

import com.sece.leaderboard.dto.UploadResponseDto;
import com.sece.leaderboard.entity.PlatformAccount;
import com.sece.leaderboard.entity.Student;
import com.sece.leaderboard.repository.ArchivedAssessmentRepository;
import com.sece.leaderboard.repository.ArchivedPlatformPerformanceRepository;
import com.sece.leaderboard.repository.AssessmentRepository;
import com.sece.leaderboard.repository.PlatformAccountRepository;
import com.sece.leaderboard.repository.PlatformPerformanceRepository;
import com.sece.leaderboard.repository.StudentRepository;
import com.sece.leaderboard.repository.TrackingWeekRepository;
import com.sece.leaderboard.repository.WeeklyPlatformPerformanceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ExcelDatabaseSeeder {

    private static final Logger log = LoggerFactory.getLogger(ExcelDatabaseSeeder.class);
    private static final Pattern WEEK_FOLDER = Pattern.compile("^score\\s*-\\s*(\\d{2}\\.\\d{2}\\.\\d{4})$", Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter FOLDER_DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT);
    private static final List<String> PLATFORM_ORDER = List.of(
            "LeetCode", "SkillRack", "Codeforces", "AtCoder", "Digri"
    );

    private final ExcelImportService excelImportService;
    private final StudentRepository studentRepository;
    private final PlatformAccountRepository platformAccountRepository;
    private final PlatformPerformanceRepository platformPerformanceRepository;
    private final AssessmentRepository assessmentRepository;
    private final TrackingWeekRepository trackingWeekRepository;
    private final WeeklyPlatformPerformanceRepository weeklyPerformanceRepository;
    private final ArchivedPlatformPerformanceRepository archivedPerformanceRepository;
    private final ArchivedAssessmentRepository archivedAssessmentRepository;
    private final Path sourceDirectory;

    public ExcelDatabaseSeeder(
            ExcelImportService excelImportService,
            StudentRepository studentRepository,
            PlatformAccountRepository platformAccountRepository,
            PlatformPerformanceRepository platformPerformanceRepository,
            AssessmentRepository assessmentRepository,
            TrackingWeekRepository trackingWeekRepository,
            WeeklyPlatformPerformanceRepository weeklyPerformanceRepository,
            String sourceDirectory
    ) {
        this(
                excelImportService,
                studentRepository,
                platformAccountRepository,
                platformPerformanceRepository,
                assessmentRepository,
                trackingWeekRepository,
                weeklyPerformanceRepository,
                null,
                null,
                sourceDirectory
        );
    }

    @Autowired
    public ExcelDatabaseSeeder(
            ExcelImportService excelImportService,
            StudentRepository studentRepository,
            PlatformAccountRepository platformAccountRepository,
            PlatformPerformanceRepository platformPerformanceRepository,
            AssessmentRepository assessmentRepository,
            TrackingWeekRepository trackingWeekRepository,
            WeeklyPlatformPerformanceRepository weeklyPerformanceRepository,
            ArchivedPlatformPerformanceRepository archivedPerformanceRepository,
            ArchivedAssessmentRepository archivedAssessmentRepository,
            @Value("${app.seed.source-directory:../Platform scores}") String sourceDirectory
    ) {
        this.excelImportService = excelImportService;
        this.studentRepository = studentRepository;
        this.platformAccountRepository = platformAccountRepository;
        this.platformPerformanceRepository = platformPerformanceRepository;
        this.assessmentRepository = assessmentRepository;
        this.trackingWeekRepository = trackingWeekRepository;
        this.weeklyPerformanceRepository = weeklyPerformanceRepository;
        this.archivedPerformanceRepository = archivedPerformanceRepository;
        this.archivedAssessmentRepository = archivedAssessmentRepository;
        this.sourceDirectory = resolveSourceDirectory(sourceDirectory);
    }

    private static Path resolveSourceDirectory(String configuredDirectory) {
        Path primary = Path.of(configuredDirectory).toAbsolutePath().normalize();
        if (Files.isDirectory(primary)) {
            return primary;
        }
        if ("../Platform scores".equals(configuredDirectory)) {
            Path localFallback = Path.of("Platform scores").toAbsolutePath().normalize();
            if (Files.isDirectory(localFallback)) {
                return localFallback;
            }
        }
        return primary;
    }

    @Transactional
    public void seed() {
        ensureDatabaseIsEmpty();
        importSnapshots(new ExcelSeedContext());
    }

    @Transactional
    public void clearAndSeed() {
        if (archivedAssessmentRepository != null) {
            archivedAssessmentRepository.deleteAllInBatch();
        }
        if (archivedPerformanceRepository != null) {
            archivedPerformanceRepository.deleteAllInBatch();
        }
        assessmentRepository.deleteAllInBatch();
        weeklyPerformanceRepository.deleteAllInBatch();
        platformPerformanceRepository.deleteAllInBatch();
        platformAccountRepository.deleteAllInBatch();
        studentRepository.deleteAllInBatch();
        trackingWeekRepository.deleteAllInBatch();
        importSnapshots(new ExcelSeedContext());
    }

    @Transactional
    public void backfillExistingData() {
        if (studentRepository.count() == 0) {
            throw new IllegalStateException("Existing-data backfill requires a populated legacy student table.");
        }
        if (trackingWeekRepository.count() != 0 || weeklyPerformanceRepository.count() != 0) {
            throw new IllegalStateException("Existing-data backfill requires an empty week-tracking dataset.");
        }

        ExcelSeedContext seedContext = new ExcelSeedContext();
        for (Student student : studentRepository.findAll()) {
            String key = student.getRegisterNumber().trim().toUpperCase(Locale.ROOT);
            Student previous = seedContext.students.putIfAbsent(key, student);
            if (previous != null && !previous.getId().equals(student.getId())) {
                throw new IllegalStateException(
                        "Cannot safely backfill duplicate case-insensitive register number: " + student.getRegisterNumber()
                );
            }
        }
        for (PlatformAccount account : platformAccountRepository.findAll()) {
            ExcelSeedContext.PlatformAccountKey key = new ExcelSeedContext.PlatformAccountKey(
                    account.getStudent().getId(), account.getPlatform().getId()
            );
            seedContext.platformAccounts.put(key, account);
        }

        importSnapshots(seedContext);
    }

    private void importSnapshots(ExcelSeedContext seedContext) {
        List<SeedWorkbook> workbooks = discoverWorkbooks();
        Set<SeedImportKey> importedPlatforms = new HashSet<>();

        for (SeedWorkbook workbook : workbooks) {
            UploadResponseDto response;
            boolean replaceExistingWeekData = importedPlatforms.add(
                    new SeedImportKey(workbook.weekDate(), workbook.platform())
            );
            Set<String> includedSheets = workbook.platform().equals("SkillRack")
                    && workbook.path().getFileName().toString().toLowerCase(Locale.ROOT).contains("pgp")
                    ? Set.of("PGP Report")
                    : Set.of();
            try (InputStream inputStream = Files.newInputStream(workbook.path())) {
                response = excelImportService.importSeedWorkbook(
                        inputStream,
                        workbook.weekDate(),
                        includedSheets,
                        replaceExistingWeekData,
                        seedContext
                );
            } catch (IOException e) {
                throw new IllegalStateException("Unable to read seed workbook: " + workbook.path(), e);
            }

            if (response == null
                    || !response.isSuccess()
                    || response.getTotalRowsProcessed() == 0
                    || (response.getFailedRows() != null && !response.getFailedRows().isEmpty())) {
                String message = response == null ? "No import result was returned" : response.getMessage();
                throw new IllegalStateException("Seeding failed for " + workbook.path().getFileName() + ": " + message);
            }

            log.info("Seeded {} rows from {} for week {}",
                    response.getTotalRowsProcessed(), workbook.path().getFileName(), workbook.weekDate());
            if (response.getWarnings() != null && !response.getWarnings().isEmpty()) {
                log.warn("Workbook {} had skipped sheets: {}",
                        workbook.path().getFileName(), response.getWarnings());
            }
        }
    }

    private List<SeedWorkbook> discoverWorkbooks() {
        if (!Files.isDirectory(sourceDirectory) || !Files.isReadable(sourceDirectory)) {
            throw new IllegalStateException("Seed snapshot directory is missing or unreadable: " + sourceDirectory);
        }

        List<SnapshotFolder> folders = new ArrayList<>();
        try (var paths = Files.list(sourceDirectory)) {
            paths.filter(Files::isDirectory)
                    .forEach(path -> {
                        Matcher matcher = WEEK_FOLDER.matcher(path.getFileName().toString());
                        if (!matcher.matches()) {
                            return;
                        }
                        try {
                            folders.add(new SnapshotFolder(LocalDate.parse(matcher.group(1), FOLDER_DATE), path));
                        } catch (DateTimeParseException e) {
                            throw new IllegalStateException("Invalid snapshot folder date: " + path.getFileName(), e);
                        }
                    });
        } catch (IOException e) {
            throw new IllegalStateException("Unable to discover snapshot folders in " + sourceDirectory, e);
        }

        folders.sort(Comparator.comparing(SnapshotFolder::weekDate));
        if (folders.isEmpty()) {
            throw new IllegalStateException("No dated 'score - dd.MM.yyyy' snapshot folders found in " + sourceDirectory);
        }

        List<SeedWorkbook> workbooks = new ArrayList<>();
        for (SnapshotFolder folder : folders) {
            Map<String, List<Path>> filesByPlatform = new LinkedHashMap<>();
            for (String platform : PLATFORM_ORDER) {
                filesByPlatform.put(platform, new ArrayList<>());
            }
            try (var paths = Files.list(folder.path())) {
                paths.filter(Files::isRegularFile)
                        .filter(Files::isReadable)
                        .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".xlsx"))
                        .filter(path -> !path.getFileName().toString().startsWith("~$"))
                        .forEach(path -> {
                            String platform = detectPlatformFromFileName(path.getFileName().toString());
                            if (platform != null) {
                                filesByPlatform.get(platform).add(path);
                            }
                        });
            } catch (IOException e) {
                throw new IllegalStateException("Unable to read snapshot folder " + folder.path(), e);
            }

            int folderWorkbookCount = 0;
            for (String platform : PLATFORM_ORDER) {
                List<Path> platformFiles = filesByPlatform.get(platform);
                platformFiles.sort(Comparator.comparing(path -> path.getFileName().toString()));
                for (Path path : platformFiles) {
                    workbooks.add(new SeedWorkbook(folder.weekDate(), path, platform));
                    folderWorkbookCount++;
                }
            }
            if (folderWorkbookCount == 0) {
                throw new IllegalStateException(
                        "Snapshot folder " + folder.path().getFileName()
                                + " must contain at least one platform workbook (LeetCode, PGP/SkillRack, Codeforces, AtCoder, or Digri)."
                );
            }
        }
        return workbooks;
    }

    private static String detectPlatformFromFileName(String rawFileName) {
        String fileName = rawFileName.toLowerCase(Locale.ROOT);
        if (fileName.contains("leetcode")) {
            return "LeetCode";
        }
        if (fileName.contains("pgp") || fileName.contains("skillrack")) {
            return "SkillRack";
        }
        if (fileName.contains("codeforces")) {
            return "Codeforces";
        }
        if (fileName.contains("atcoder")) {
            return "AtCoder";
        }
        if (fileName.contains("digri") || fileName.contains("degre")
                || fileName.contains("degree") || fileName.contains("assessment")) {
            return "Digri";
        }
        return null;
    }

    private void ensureDatabaseIsEmpty() {
        if (studentRepository.count() > 0
                || platformAccountRepository.count() > 0
                || platformPerformanceRepository.count() > 0
                || assessmentRepository.count() > 0
                || trackingWeekRepository.count() > 0
                || weeklyPerformanceRepository.count() > 0) {
            throw new IllegalStateException(
                    "Seeding is limited to an empty dataset to prevent duplicate assessments; "
                            + "student data or week history already exists."
            );
        }
    }

    private record SnapshotFolder(LocalDate weekDate, Path path) {}

    private record SeedWorkbook(LocalDate weekDate, Path path, String platform) {}

    private record SeedImportKey(LocalDate weekDate, String platform) {}
}

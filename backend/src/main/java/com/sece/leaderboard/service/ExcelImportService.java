package com.sece.leaderboard.service;

import com.sece.leaderboard.dto.UploadResponseDto;
import com.sece.leaderboard.dto.BatchUploadFileResultDto;
import com.sece.leaderboard.dto.BatchUploadResponseDto;
import com.sece.leaderboard.entity.Assessment;
import com.sece.leaderboard.entity.CodingPlatform;
import com.sece.leaderboard.entity.PlatformAccount;
import com.sece.leaderboard.entity.PlatformPerformance;
import com.sece.leaderboard.entity.Student;
import com.sece.leaderboard.entity.TrackingWeek;
import com.sece.leaderboard.entity.WeeklyPlatformPerformance;
import com.sece.leaderboard.exception.BatchUploadException;
import com.sece.leaderboard.repository.*;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.apache.poi.ss.usermodel.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class ExcelImportService {

    private static final Logger log = LoggerFactory.getLogger(ExcelImportService.class);

    private final StudentRepository studentRepository;
    private final CodingPlatformRepository codingPlatformRepository;
    private final PlatformAccountRepository platformAccountRepository;
    private final AssessmentRepository assessmentRepository;
    private final WeekTrackingService weekTrackingService;

    public ExcelImportService(StudentRepository studentRepository,
                              CodingPlatformRepository codingPlatformRepository,
                              PlatformAccountRepository platformAccountRepository,
                              AssessmentRepository assessmentRepository,
                              WeekTrackingService weekTrackingService) {
        this.studentRepository = studentRepository;
        this.codingPlatformRepository = codingPlatformRepository;
        this.platformAccountRepository = platformAccountRepository;
        this.assessmentRepository = assessmentRepository;
        this.weekTrackingService = weekTrackingService;
    }

    @Transactional
    public UploadResponseDto importExcelFile(MultipartFile file) {
        return importExcelFile(file, LocalDate.now());
    }

    @Transactional
    public UploadResponseDto importExcelFile(MultipartFile file, LocalDate weekDate) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded Excel file is empty");
        }
        if (weekDate == null) {
            throw new IllegalArgumentException("Week date is required");
        }

        try {
            byte[] contents = file.getBytes();
            String platform = resolvePlatform(safeFileName(file, 0), contents, null);
            return importWorkbook(
                    new ByteArrayInputStream(contents),
                    weekDate,
                    Set.of(),
                    true,
                    null,
                    platform
            );
        } catch (IOException e) {
            log.error("Failed to read uploaded Excel file", e);
            throw new RuntimeException("Error processing Excel file: " + e.getMessage(), e);
        }
    }

    @Transactional
    public UploadResponseDto importExcelFile(InputStream inputStream) {
        return importExcelFile(inputStream, LocalDate.now(), Set.of());
    }

    @Transactional
    public UploadResponseDto importExcelFile(InputStream inputStream, LocalDate weekDate) {
        return importExcelFile(inputStream, weekDate, Set.of());
    }

    @Transactional
    public UploadResponseDto importExcelFile(InputStream inputStream, LocalDate weekDate, Set<String> includedSheetNames) {
        return importExcelFile(inputStream, weekDate, includedSheetNames, true);
    }

    @Transactional
    public UploadResponseDto importExcelFile(InputStream inputStream, LocalDate weekDate,
                                             Set<String> includedSheetNames, boolean replaceExistingWeekData) {
        return importWorkbook(inputStream, weekDate, includedSheetNames, replaceExistingWeekData);
    }

    @Transactional
    public UploadResponseDto importSeedWorkbook(InputStream inputStream, LocalDate weekDate,
                                                Set<String> includedSheetNames, boolean replaceExistingWeekData,
                                                ExcelSeedContext seedContext) {
        return importWorkbook(inputStream, weekDate, includedSheetNames, replaceExistingWeekData, seedContext);
    }

    @Transactional
    public BatchUploadResponseDto importBatch(MultipartFile[] files, LocalDate weekDate,
                                              List<String> platformOverrides) {
        if (files == null || files.length == 0) {
            throw new IllegalArgumentException("At least one Excel file is required.");
        }
        if (weekDate == null) {
            weekDate = LocalDate.now();
        }
        if (platformOverrides != null && platformOverrides.size() > files.length) {
            throw new IllegalArgumentException("The platforms list cannot contain more entries than the files list.");
        }

        List<PreparedBatchFile> preparedFiles = new ArrayList<>();
        for (int i = 0; i < files.length; i++) {
            MultipartFile file = files[i];
            String fileName = safeFileName(file, i);
            try {
                if (file == null || file.isEmpty()) {
                    throw new IllegalArgumentException("File is empty.");
                }
                byte[] contents = file.getBytes();
                String override = platformOverrides != null && i < platformOverrides.size()
                        ? platformOverrides.get(i)
                        : null;
                String platform = resolvePlatform(fileName, contents, override);
                preparedFiles.add(new PreparedBatchFile(fileName, contents, platform));
            } catch (Exception exception) {
                String message = "Unable to prepare file '" + fileName + "': " + exceptionMessage(exception);
                List<BatchUploadFileResultDto> results = new ArrayList<>();
                for (int j = 0; j < files.length; j++) {
                    String otherName = safeFileName(files[j], j);
                    if (j == i) {
                        results.add(new BatchUploadFileResultDto(otherName, null, 0, "FAILED", message));
                    } else {
                        String knownPlatform = j < preparedFiles.size() ? preparedFiles.get(j).platform() : null;
                        results.add(new BatchUploadFileResultDto(otherName, knownPlatform, 0, "NOT_PROCESSED", null));
                    }
                }
                throw new BatchUploadException(
                        message,
                        new BatchUploadResponseDto(weekDate.toString(), 0, results, false),
                        exception
                );
            }
        }

        boolean archiveRollover = weekTrackingService.wouldArchiveOnBeginWeek(weekDate);
        Set<String> replacedPlatforms = new HashSet<>();
        List<BatchUploadFileResultDto> results = new ArrayList<>();
        int attemptedFiles = 0;
        for (int i = 0; i < preparedFiles.size(); i++) {
            PreparedBatchFile file = preparedFiles.get(i);
            attemptedFiles++;
            try {
                boolean replacePlatformRows = replacedPlatforms.add(file.platform());
                UploadResponseDto importResult = importWorkbook(
                        new ByteArrayInputStream(file.contents()),
                        weekDate,
                        Set.of(),
                        replacePlatformRows,
                        null,
                        file.platform()
                );
                if (!importResult.isSuccess()) {
                    throw new IllegalArgumentException(importResult.getMessage());
                }
                results.add(new BatchUploadFileResultDto(
                        file.fileName(),
                        file.platform(),
                        importResult.getTotalRowsProcessed(),
                        "SUCCESS",
                        importResult.getMessage()
                ));
            } catch (Exception exception) {
                String message = "Import failed for file '" + file.fileName() + "': " + exceptionMessage(exception);
                List<BatchUploadFileResultDto> rolledBackResults = new ArrayList<>();
                for (int j = 0; j < preparedFiles.size(); j++) {
                    PreparedBatchFile other = preparedFiles.get(j);
                    if (j < i) {
                        BatchUploadFileResultDto previous = results.get(j);
                        rolledBackResults.add(new BatchUploadFileResultDto(
                                previous.fileName(), previous.detectedPlatform(), previous.rowsProcessed(),
                                "ROLLED_BACK", "This file was rolled back with the batch."
                        ));
                    } else if (j == i) {
                        rolledBackResults.add(new BatchUploadFileResultDto(
                                other.fileName(), other.platform(), 0, "FAILED", exceptionMessage(exception)
                        ));
                    } else {
                        rolledBackResults.add(new BatchUploadFileResultDto(
                                other.fileName(), other.platform(), 0, "NOT_PROCESSED", null
                        ));
                    }
                }
                throw new BatchUploadException(
                        message,
                        new BatchUploadResponseDto(weekDate.toString(), attemptedFiles, rolledBackResults, false),
                        exception
                );
            }
        }

        return new BatchUploadResponseDto(weekDate.toString(), attemptedFiles, results, archiveRollover);
    }

    private UploadResponseDto importWorkbook(InputStream inputStream, LocalDate weekDate,
                                             Set<String> includedSheetNames, boolean replaceExistingWeekData) {
        return importWorkbook(inputStream, weekDate, includedSheetNames, replaceExistingWeekData, null);
    }

    private UploadResponseDto importWorkbook(InputStream inputStream, LocalDate weekDate,
                                             Set<String> includedSheetNames, boolean replaceExistingWeekData,
                                             ExcelSeedContext seedContext) {
        return importWorkbook(
                inputStream, weekDate, includedSheetNames, replaceExistingWeekData, seedContext, null
        );
    }

    private UploadResponseDto importWorkbook(InputStream inputStream, LocalDate weekDate,
                                             Set<String> includedSheetNames, boolean replaceExistingWeekData,
                                             ExcelSeedContext seedContext, String platformOverride) {
        if (inputStream == null) {
            throw new IllegalArgumentException("Excel input stream is required");
        }
        if (weekDate == null) {
            throw new IllegalArgumentException("Week date is required");
        }

        int totalRowsParsed = 0;
        int studentsInserted = 0;
        int studentsUpdated = 0;
        int platformRecordsUpdated = 0;
        List<String> failedRows = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        String detectedFileType = "Unknown";

        try (InputStream is = inputStream;
             Workbook workbook = WorkbookFactory.create(is)) {
            List<SheetImportContext> sheetContexts = new ArrayList<>();
            Set<String> includedNames = includedSheetNames == null
                    ? Set.of()
                    : includedSheetNames.stream().map(name -> name.trim().toLowerCase(Locale.ROOT))
                    .collect(java.util.stream.Collectors.toSet());
            for (int s = 0; s < workbook.getNumberOfSheets(); s++) {
                Sheet sheet = workbook.getSheetAt(s);
                String sheetName = sheet.getSheetName().trim();
                log.info("Processing Excel sheet [{}]: {}", s, sheetName);
                if (!includedNames.isEmpty() && !includedNames.contains(sheetName.toLowerCase(Locale.ROOT))) {
                    warnings.add("Sheet '" + sheetName + "': Not an intended import sheet, skipped.");
                    continue;
                }

                int headerRowNum = findHeaderRow(sheet);
                if (headerRowNum == -1) {
                    warnings.add("Sheet '" + sheetName + "': No recognizable student header row detected, skipped.");
                    continue;
                }

                Row headerRow = sheet.getRow(headerRowNum);
                Map<String, Integer> colMap = mapHeadersDynamically(headerRow);
                if (!colMap.containsKey("REG_NO") && !colMap.containsKey("NAME")) {
                    warnings.add("Sheet '" + sheetName + "': Neither Register/Roll No nor Name column detected, skipped.");
                    continue;
                }

                String sheetPlatform = platformOverride == null
                        ? detectPlatformForSheet(sheetName, colMap)
                        : platformOverride;
                if ("Unknown".equalsIgnoreCase(sheetPlatform)) {
                    warnings.add("Sheet '" + sheetName + "': Platform could not be identified, skipped.");
                    continue;
                }

                String rawCodeHeader = getCodeHeaderName(headerRow);
                String testName = extractTestName(rawCodeHeader, sheetName);
                String inferredBatch = inferBatchFromSheet(sheetName);
                List<Integer> digriAssessmentCols = findDigriAssessmentColumns(headerRow, colMap, sheetName, sheetPlatform);
                sheetContexts.add(new SheetImportContext(
                        sheet, sheetName, headerRowNum, headerRow, colMap, sheetPlatform, testName,
                        inferredBatch, digriAssessmentCols
                ));
            }

            if (sheetContexts.isEmpty()) {
                throw new IllegalArgumentException("Workbook has no recognizable platform sheets to import.");
            }

            TrackingWeek trackingWeek = weekTrackingService.beginWeek(weekDate);
            List<CodingPlatform> targetPlatforms = sheetContexts.stream()
                    .map(context -> getOrCreatePlatform(context.sheetPlatform(), seedContext))
                    .distinct()
                    .toList();
            if (replaceExistingWeekData) {
                weekTrackingService.replaceWeekData(
                        trackingWeek,
                        targetPlatforms.stream().map(CodingPlatform::getId).toList()
                );
            }
            Map<WeekTrackingService.WeeklyPerformanceKey, WeeklyPlatformPerformance> weeklyPerformanceCache =
                    seedContext == null
                    ? weekTrackingService.loadWeeklyPerformanceCache(
                            trackingWeek, targetPlatforms.stream().map(CodingPlatform::getId).toList()
                    )
                    : seedContext.weeklyPerformance;

            for (SheetImportContext context : sheetContexts) {
                detectedFileType = context.sheetPlatform().toLowerCase(Locale.ROOT);
                Sheet sheet = context.sheet();
                String sheetName = context.sheetName();
                Map<String, Integer> colMap = context.colMap();
                for (int r = context.headerRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
                    Row row = sheet.getRow(r);
                    if (row == null) continue;

                    // 1. Dynamic Register Number Extraction & Validation
                    String regNo = extractValidRegisterNumber(row, colMap.get("REG_NO"));
                    String name = getCleanStringValue(row, colMap.get("NAME"));

                    // Skip empty rows
                    if ((regNo == null || regNo.isBlank()) && (name == null || name.isBlank())) {
                        continue;
                    }

                    if (regNo == null || regNo.isBlank()) {
                        failedRows.add("Row " + (r + 1) + " in '" + sheetName + "': Skipped due to missing Register / Roll Number (Name: " + (name != null ? name : "N/A") + ")");
                        continue;
                    }

                    totalRowsParsed++;

                    try {
                        // 2. Student Upsert Strategy
                        String rawDept = getCleanStringValue(row, colMap.get("DEPARTMENT"));
                        String department = normalizeDepartment(rawDept);
                        String rawSection = getCleanStringValue(row, colMap.get("SECTION"));
                        String section = extractSection(rawDept, rawSection);

                        String rawGender = getCleanStringValue(row, colMap.get("GENDER"));
                        String gender = normalizeGender(rawGender);

                        String subBatch = getCleanStringValue(row, colMap.get("BATCH"));
                        String batch = (subBatch != null && subBatch.matches(".*202\\d.*")) ? subBatch : context.inferredBatch();
                        int academicYear = determineAcademicYear(getIntValue(row, colMap.get("ACADEMIC_YEAR"), null), batch, sheetName);

                        String studentCacheKey = regNo.trim().toUpperCase(Locale.ROOT);
                        Optional<Student> existingOpt = seedContext == null
                                ? studentRepository.findByRegisterNumberIgnoreCase(regNo)
                                : Optional.ofNullable(seedContext.students.get(studentCacheKey));
                        Student student;
                        if (existingOpt.isPresent()) {
                            student = existingOpt.get();
                            if (name != null && !name.isBlank()) student.setName(name.trim());
                            student.setDepartment(department);
                            student.setSection(section);
                            student.setBatch(batch);
                            student.setAcademicYear(academicYear);
                            if (rawGender != null && !rawGender.isBlank()) {
                                student.setGender(gender);
                            }
                            student = studentRepository.save(student);
                            studentsUpdated++;
                        } else {
                            student = new Student(regNo, name != null && !name.isBlank() ? name.trim() : "Student " + regNo,
                                    academicYear, department, section, batch, gender);
                            student = studentRepository.save(student);
                            studentsInserted++;
                        }
                        if (seedContext != null) {
                            seedContext.students.put(studentCacheKey, student);
                        }

                        // 3. Platform Performance Isolation
                        boolean performanceUpdated = updatePlatformPerformance(
                                student, row, context.headerRow(), colMap, context.sheetPlatform(),
                                context.testName(), context.digriAssessmentCols(), trackingWeek,
                                seedContext, weeklyPerformanceCache
                        );

                        if (performanceUpdated) {
                            platformRecordsUpdated++;
                        }

                    } catch (Exception rowEx) {
                        log.warn("Error processing row {} for regNo {}: {}", r + 1, regNo, rowEx.getMessage());
                        failedRows.add("Row " + (r + 1) + " (" + regNo + "): " + rowEx.getMessage());
                    }
                }
            }

            if (totalRowsParsed == 0) {
                throw new IllegalArgumentException("Workbook contains no valid student records.");
            }

            String summaryMessage = String.format(
                    "Excel ingestion completed. %d rows parsed: %d students inserted, %d updated, %d platform performance records synchronized.",
                    totalRowsParsed, studentsInserted, studentsUpdated, platformRecordsUpdated
            );

            boolean success = failedRows.isEmpty();
            if (success) {
                weekTrackingService.refreshCurrentPerformance(seedContext == null);
            } else {
                summaryMessage += " Import was rolled back because one or more rows failed validation.";
                TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            }

            return new UploadResponseDto(
                    success,
                    summaryMessage,
                    totalRowsParsed,
                    studentsInserted,
                    studentsUpdated,
                    platformRecordsUpdated,
                    detectedFileType,
                    failedRows,
                    warnings
            );

        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to parse and ingest Excel file", e);
            throw new RuntimeException("Error processing Excel file: " + e.getMessage(), e);
        }
    }

    private String resolvePlatform(String fileName, byte[] contents, String override) throws IOException {
        if (override != null && !override.isBlank()) {
            return canonicalPlatform(override);
        }

        String byFileName = detectPlatformForSheet(fileName, Map.of());
        if (!"Unknown".equals(byFileName)) {
            return byFileName;
        }

        Set<String> detectedPlatforms = new LinkedHashSet<>();
        try (InputStream input = new ByteArrayInputStream(contents);
             Workbook workbook = WorkbookFactory.create(input)) {
            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                Sheet sheet = workbook.getSheetAt(i);
                int headerRowNumber = findHeaderRow(sheet);
                if (headerRowNumber < 0) {
                    continue;
                }
                Map<String, Integer> columns = mapHeadersDynamically(sheet.getRow(headerRowNumber));
                String detected = detectPlatformForSheet(sheet.getSheetName(), columns);
                if (!"Unknown".equals(detected)) {
                    detectedPlatforms.add(detected);
                }
            }
        }

        if (detectedPlatforms.size() == 1) {
            return detectedPlatforms.iterator().next();
        }
        if (detectedPlatforms.size() > 1) {
            throw new IllegalArgumentException(
                    "Workbook contains multiple platform types; upload one platform per file or choose an override."
            );
        }
        throw new IllegalArgumentException(
                "Unable to identify a supported platform from the filename or workbook headers."
        );
    }

    private String canonicalPlatform(String value) {
        String normalized = value.trim().replaceAll("[^A-Za-z]", "").toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "LEETCODE" -> "LeetCode";
            case "CODEFORCES", "CF" -> "Codeforces";
            case "ATCODER", "AC" -> "AtCoder";
            case "SKILLRACK", "PGP" -> "SkillRack";
            case "DIGRI", "DEGRE", "DEGREE", "DEGREAI", "DEGREEAI" -> "Digri";
            default -> throw new IllegalArgumentException(
                    "Unsupported platform override '" + value + "'. Choose LeetCode, SkillRack, Codeforces, AtCoder, or Digri."
            );
        };
    }

    private String safeFileName(MultipartFile file, int index) {
        if (file == null || file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()) {
            return "file-" + (index + 1);
        }
        return file.getOriginalFilename();
    }

    private String exceptionMessage(Exception exception) {
        Throwable cause = exception;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank() ? exception.getClass().getSimpleName() : message;
    }

    private record PreparedBatchFile(String fileName, byte[] contents, String platform) {}

    private record SheetImportContext(Sheet sheet, String sheetName, int headerRowNum, Row headerRow,
                                      Map<String, Integer> colMap, String sheetPlatform, String testName,
                                      String inferredBatch, List<Integer> digriAssessmentCols) {}

    private Assessment newAssessment(Student student, CodingPlatform platform, TrackingWeek week,
                                     String name, BigDecimal score, BigDecimal codeScore, BigDecimal mcqScore) {
        Assessment assessment = new Assessment(
                student,
                platform,
                name == null || name.isBlank() ? "Digri Assessment" : name,
                week.getWeekDate(),
                score,
                codeScore,
                mcqScore,
                null
        );
        assessment.setTrackingWeek(week);
        return assessment;
    }

    private void validateDigriMark(BigDecimal mark) {
        if (mark.compareTo(BigDecimal.ZERO) < 0 || mark.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("Digri assessment marks must be between 0 and 100.");
        }
    }

    /**
     * Isolated Platform Performance update logic.
     * Keeps each imported platform's weekly record separate from other platforms.
     */
    private boolean updatePlatformPerformance(Student student, Row row, Row headerRow, Map<String, Integer> colMap,
                                              String sheetPlatform, String testName, List<Integer> digriAssessmentCols,
                                              TrackingWeek trackingWeek, ExcelSeedContext seedContext,
                                              Map<WeekTrackingService.WeeklyPerformanceKey, WeeklyPlatformPerformance>
                                                      weeklyPerformanceCache) {
        boolean updated = false;

        // --- A. LEETCODE PLATFORM ---
        if ("LeetCode".equalsIgnoreCase(sheetPlatform)) {
            CodingPlatform platform = getOrCreatePlatform("LeetCode", seedContext);

            String leetcodeUsername = getCleanStringValue(row, colMap.get("LEETCODE_ID"));
            if (leetcodeUsername != null && !leetcodeUsername.isBlank()) {
                savePlatformAccount(student, platform, leetcodeUsername.trim(), seedContext);
            }

            PlatformPerformance perf = new PlatformPerformance(student, platform);

            Integer solved = getIntValue(row, colMap.get("SOLVED_TOTAL"), null);
            BigDecimal rating = getBigDecimalValue(row, colMap.get("CONTEST_RATING"), null);
            Long globalRank = getLongValue(row, colMap.get("GLOBAL_RANK"), null);

            perf.setProblemsSolved(solved);
            if (rating != null) {
                perf.setContestRating(rating);
                perf.setRating(rating);
            }
            if (globalRank != null) perf.setGlobalRank(globalRank);

            perf.setUpdatedAt(ZonedDateTime.now());
            weekTrackingService.saveWeeklyPerformance(trackingWeek, student, platform, perf, weeklyPerformanceCache);
            updated = true;
        }

        // --- B. SKILLRACK PLATFORM (CUMULATIVE PGP) ---
        if ("SkillRack".equalsIgnoreCase(sheetPlatform) || colMap.containsKey("PROGRAMS_SOLVED") || colMap.containsKey("TOTAL_POINTS")) {
            CodingPlatform platform = getOrCreatePlatform("SkillRack", seedContext);

            PlatformPerformance perf = new PlatformPerformance(student, platform);

            Integer solved = getIntValue(row, colMap.get("PROGRAMS_SOLVED"), null);
            Integer points = getIntValue(row, colMap.get("TOTAL_POINTS"), null);
            Integer aptitude = getIntValue(row, colMap.get("APTITUDE_SCORE"), null);
            Long skillrackRank = getLongValue(row, colMap.get("SKILLRACK_RANK"), null);

            perf.setProblemsSolved(solved);
            perf.setRating(points == null ? null : BigDecimal.valueOf(points));
            if (aptitude != null) perf.setAssessmentScore(BigDecimal.valueOf(aptitude));
            if (skillrackRank != null) perf.setGlobalRank(skillrackRank);

            perf.setUpdatedAt(ZonedDateTime.now());
            weekTrackingService.saveWeeklyPerformance(trackingWeek, student, platform, perf, weeklyPerformanceCache);
            updated = true;
        }

        // --- C. DIGRI ASSESSMENTS ---
        if ("Digri".equalsIgnoreCase(sheetPlatform)
                || colMap.containsKey("DIGRI_AVG")
                || colMap.containsKey("DIGRI_SCORE")
                || colMap.containsKey("DIGRI_ID")
                || colMap.containsKey("WEEKLY_SCORE")
                || colMap.containsKey("WEEKLY_CODE")
                || colMap.containsKey("WEEKLY_MCQ")) {
            CodingPlatform platform = getOrCreatePlatform("Digri", seedContext);

            String digriUsername = getCleanStringValue(row, colMap.get("DIGRI_ID"));
            if (digriUsername != null && !digriUsername.isBlank()) {
                savePlatformAccount(student, platform, digriUsername.trim(), seedContext);
            }
            String rowAssessmentName = getCleanStringValue(row, colMap.get("DIGRI_ASSESSMENT_NAME"));

            BigDecimal sum = BigDecimal.ZERO;
            int count = 0;
            for (Integer colIdx : digriAssessmentCols) {
                BigDecimal mark = getBigDecimalValue(row, colIdx, null);
                if (mark == null) {
                    continue;
                }
                validateDigriMark(mark);
                String assessmentName = getCellString(headerRow.getCell(colIdx)).trim();
                if (rowAssessmentName != null && !rowAssessmentName.isBlank()) {
                    assessmentName = rowAssessmentName.trim();
                } else if (assessmentName.isBlank()) {
                    assessmentName = testName;
                }
                assessmentRepository.save(newAssessment(
                        student, platform, trackingWeek, assessmentName, mark, null, null
                ));
                sum = sum.add(mark);
                count++;
            }

            BigDecimal directMark = getBigDecimalValue(row, colMap.get("DIGRI_SCORE"), null);
            if (directMark == null) {
                directMark = getBigDecimalValue(row, colMap.get("DIGRI_AVG"), null);
            }
            if (directMark == null) {
                directMark = getBigDecimalValue(row, colMap.get("WEEKLY_SCORE"), null);
            }
            if (count == 0 && directMark != null) {
                validateDigriMark(directMark);
                assessmentRepository.save(newAssessment(
                        student, platform, trackingWeek,
                        rowAssessmentName == null || rowAssessmentName.isBlank() ? testName : rowAssessmentName.trim(),
                        directMark,
                        getBigDecimalValue(row, colMap.get("WEEKLY_CODE"), null),
                        getBigDecimalValue(row, colMap.get("WEEKLY_MCQ"), null)
                ));
                sum = directMark;
                count = 1;
            }

            PlatformPerformance perf = new PlatformPerformance(student, platform);
            if (count > 0) {
                perf.setAssessmentScore(sum.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP));
                Long rank = getLongValue(row, colMap.get("WEEKLY_RANK"), null);
                if (rank != null) {
                    perf.setAssessmentRank(rank);
                }
                updated = true;
            } else {
                perf.setAssessmentScore(null);
            }
            Integer solved = getIntValue(row, colMap.get("DIGRI_SOLVED"), null);
            if (solved != null) {
                perf.setProblemsSolved(solved);
                updated = true;
            }
            if (updated) {
                perf.setUpdatedAt(ZonedDateTime.now());
                weekTrackingService.saveWeeklyPerformance(trackingWeek, student, platform, perf, weeklyPerformanceCache);
            }
        }

        // --- E. ATCODER PLATFORM ---
        if ("AtCoder".equalsIgnoreCase(sheetPlatform) || colMap.containsKey("ATCODER_RATING") || colMap.containsKey("ATCODER_ID")
                || colMap.containsKey("ATCODER_RANK") || colMap.containsKey("ATCODER_SOLVED")) {
            CodingPlatform platform = getOrCreatePlatform("AtCoder", seedContext);

            String acUsername = getCleanStringValue(row, colMap.get("ATCODER_ID"));
            String genericUsername = getCleanStringValue(row, colMap.get("PLATFORM_USERNAME"));
            if ((acUsername == null || acUsername.isBlank()) && genericUsername != null) {
                acUsername = genericUsername;
            }
            if (acUsername != null && !acUsername.isBlank()) {
                savePlatformAccount(student, platform, acUsername.trim(), seedContext);
            }

            PlatformPerformance perf = new PlatformPerformance(student, platform);

            BigDecimal rating = getBigDecimalValue(
                    row, firstColumn(colMap, "ATCODER_RATING", "CONTEST_RATING"), null
            );
            Integer solved = getIntValue(
                    row, firstColumn(colMap, "ATCODER_SOLVED", "SOLVED_TOTAL"), null
            );
            Long globalRank = getPositiveLongValue(
                    row, firstColumn(colMap, "ATCODER_RANK", "GLOBAL_RANK"), null
            );
            if (rating != null) {
                perf.setRating(rating);
                perf.setContestRating(rating);
            }
            if (solved != null) perf.setProblemsSolved(solved);
            if (globalRank != null) perf.setGlobalRank(globalRank);

            perf.setUpdatedAt(ZonedDateTime.now());
            weekTrackingService.saveWeeklyPerformance(trackingWeek, student, platform, perf, weeklyPerformanceCache);
            updated = true;
        }

        // --- F. CODEFORCES PLATFORM ---
        if ("Codeforces".equalsIgnoreCase(sheetPlatform) || colMap.containsKey("CODEFORCES_RATING") || colMap.containsKey("CODEFORCES_ID")
                || colMap.containsKey("CODEFORCES_RANK") || colMap.containsKey("CODEFORCES_SOLVED")) {
            CodingPlatform platform = getOrCreatePlatform("Codeforces", seedContext);

            String cfUsername = getCleanStringValue(row, colMap.get("CODEFORCES_ID"));
            String genericUsername = getCleanStringValue(row, colMap.get("PLATFORM_USERNAME"));
            if ((cfUsername == null || cfUsername.isBlank()) && genericUsername != null) {
                cfUsername = genericUsername;
            }
            if (cfUsername != null && !cfUsername.isBlank()) {
                savePlatformAccount(student, platform, cfUsername.trim(), seedContext);
            }

            PlatformPerformance perf = new PlatformPerformance(student, platform);

            BigDecimal rating = getBigDecimalValue(
                    row, firstColumn(colMap, "CODEFORCES_RATING", "CONTEST_RATING"), null
            );
            Integer solved = getIntValue(
                    row, firstColumn(colMap, "CODEFORCES_SOLVED", "SOLVED_TOTAL"), null
            );
            Long globalRank = getPositiveLongValue(
                    row, firstColumn(colMap, "CODEFORCES_RANK", "GLOBAL_RANK"), null
            );
            if (rating != null) {
                perf.setRating(rating);
                perf.setContestRating(rating);
            }
            if (solved != null) perf.setProblemsSolved(solved);
            if (globalRank != null) perf.setGlobalRank(globalRank);

            perf.setUpdatedAt(ZonedDateTime.now());
            weekTrackingService.saveWeeklyPerformance(trackingWeek, student, platform, perf, weeklyPerformanceCache);
            updated = true;
        }

        return updated;
    }

    private void savePlatformAccount(Student student, CodingPlatform platform, String username,
                                     ExcelSeedContext seedContext) {
        ExcelSeedContext.PlatformAccountKey key =
                new ExcelSeedContext.PlatformAccountKey(student.getId(), platform.getId());
        PlatformAccount account;
        if (seedContext == null) {
            account = platformAccountRepository.findByStudentIdAndPlatformId(student.getId(), platform.getId())
                    .orElseGet(() -> new PlatformAccount(student, platform, username));
        } else {
            account = seedContext.platformAccounts.get(key);
            if (account == null) {
                account = new PlatformAccount(student, platform, username);
            }
        }
        account.setPlatformUsername(username);
        account = platformAccountRepository.save(account);
        if (seedContext != null) {
            seedContext.platformAccounts.put(key, account);
        }
    }

    private CodingPlatform getOrCreatePlatform(String platformName, ExcelSeedContext seedContext) {
        String normalizedName = platformName.trim();
        if (seedContext != null) {
            CodingPlatform cached = seedContext.platforms.get(normalizedName.toUpperCase(Locale.ROOT));
            if (cached != null) {
                return cached;
            }
        }
        BigDecimal defaultWeight = switch (platformName.trim().toUpperCase()) {
            case "LEETCODE" -> BigDecimal.valueOf(30.00);
            case "SKILLRACK" -> BigDecimal.valueOf(10.00);
            case "ATCODER" -> BigDecimal.valueOf(20.00);
            case "CODEFORCES" -> BigDecimal.valueOf(20.00);
            case "DIGRI", "DEGRE.AI", "DEGREE_AI", "DEGREE.AI" -> BigDecimal.valueOf(20.00);
            default -> BigDecimal.valueOf(20.00);
        };
        CodingPlatform platform = codingPlatformRepository.findByPlatformNameIgnoreCase(normalizedName)
                .orElseGet(() -> codingPlatformRepository.save(
                        new CodingPlatform(normalizedName, defaultWeight, true)
                ));
        if (seedContext != null) {
            seedContext.platforms.put(normalizedName.toUpperCase(Locale.ROOT), platform);
        }
        return platform;
    }

    /**
     * Finds the header row index by inspecting rows 0 through 10.
     */
    private int findHeaderRow(Sheet sheet) {
        for (int r = 0; r <= Math.min(sheet.getLastRowNum(), 10); r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            for (Cell cell : row) {
                String val = getCellString(cell).toUpperCase();
                if (val.contains("ROLL NO") || val.contains("REGISTER NO") || val.contains("REGN NUMBER")
                        || val.contains("REG NO") || val.contains("NAME") || val.contains("ROLLNO")) {
                    return r;
                }
            }
        }
        return -1;
    }

    /**
     * Flexible Dynamic Header Mapping using regex patterns and alias lists.
     */
    private Map<String, Integer> mapHeadersDynamically(Row headerRow) {
        Map<String, Integer> map = new HashMap<>();

        // Pre-scan for weekly assessment markers
        boolean hasWeeklyMarkers = false;
        for (Cell cell : headerRow) {
            String name = getCellString(cell).trim().toUpperCase();
            if (name.contains("(CODE)") || name.contains("(MCQ)") || name.equals("SCORE") || name.contains("DAILY ASSESSMENT")) {
                hasWeeklyMarkers = true;
                break;
            }
        }

        for (Cell cell : headerRow) {
            int c = cell.getColumnIndex();
            String raw = getCellString(cell).trim();
            String upper = raw.toUpperCase(Locale.ROOT).replaceAll("[_-]+", " ").replaceAll("\\s+", " ");

            // 1. Student Identity (Register / Roll Number)
            if (upper.matches(".*(REGISTER\\s*NO|REGISTER\\s*NUMBER|REGN?\\s*NO|REGN?\\s*NUMBER|ROLL\\s*NO|ROLLNO|ROLL\\s*NUMBER|REG\\.?\\s*NO).*")) {
                if (!map.containsKey("REG_NO")) map.put("REG_NO", c);
            }
            // 2. Student Name
            else if (upper.matches(".*(STUDENT\\s*NAME|CANDIDATE\\s*NAME|^NAME$|FULL\\s*NAME).*")) {
                if (!map.containsKey("NAME")) map.put("NAME", c);
            }
            // 3. Department
            else if (upper.matches(".*(DEPARTMENT|BRANCH|^DEPT(\\s*-\\s*SECTION)?$).*")) {
                if (!map.containsKey("DEPARTMENT")) map.put("DEPARTMENT", c);
            }
            // 4. Batch
            else if (upper.matches(".*(ACADEMIC\\s*YEAR|^BATCH(\\s*YEAR)?$).*")) {
                if (!map.containsKey("BATCH")) map.put("BATCH", c);
            }
            // 5. Section
            else if (upper.matches(".*(^SECTION$|^SEC$).*")) {
                if (!map.containsKey("SECTION")) map.put("SECTION", c);
            }
            // 6. Year
            else if (upper.matches(".*(^YEAR$|^ACADEMIC\\s*YEAR$).*")) {
                if (!map.containsKey("ACADEMIC_YEAR")) map.put("ACADEMIC_YEAR", c);
            }
            // 7. Gender
            else if (upper.matches(".*(^GENDER$|^SEX$).*")) {
                if (!map.containsKey("GENDER")) map.put("GENDER", c);
            }

            // --- Platform Specific Columns ---
            if (upper.matches(".*(AT\\s*CODER|ATCODER|\\bAC)[\\s ]*(GLOBAL\\s*|WORLD\\s*)?RANK.*")) {
                map.put("ATCODER_RANK", c);
            } else if (upper.matches(".*(CODE\\s*FORCES|CODEFORCES|\\bCF)[\\s ]*(GLOBAL\\s*|WORLD\\s*)?RANK.*")) {
                map.put("CODEFORCES_RANK", c);
            } else if (upper.matches(".*(AT\\s*CODER|ATCODER|\\bAC)\\s*(ID|USERNAME|HANDLE).*")) {
                map.put("ATCODER_ID", c);
            } else if (upper.matches(".*(CODE\\s*FORCES|CODEFORCES|\\bCF)\\s*(ID|USERNAME|HANDLE).*")) {
                map.put("CODEFORCES_ID", c);
            } else if (upper.matches("^(HANDLE|USERNAME|USER NAME)$")) {
                map.put("PLATFORM_USERNAME", c);
            }
            // LeetCode
            else if (upper.matches(".*(LEETCODE\\s*ID|LEETCODEID|LEETCODE\\s*USERNAME|^LEETCODE$).*")) {
                map.put("LEETCODE_ID", c);
            } else if (upper.matches(".*(CONTEST\\s*RATING|^RATING$).*")) {
                map.put("CONTEST_RATING", c);
            } else if (upper.matches(".*(CONTEST(S)?\\s*ATTENDED|^CONTESTS$).*")) {
                map.put("CONTESTS_ATTENDED", c);
            } else if (upper.matches(".*(GLOBAL\\s*RANK|WORLD\\s*RANK).*")
                    || (upper.equals("RANK") && !hasWeeklyMarkers)) {
                map.put("GLOBAL_RANK", c);
            } else if (upper.matches(".*(ALL\\s*SOLVED|TOTAL\\s*SOLVED|SOLVED\\s*TOTAL|^ALL$|PROBLEMS\\s*SOLVED|^SOLVED$).*") && !hasWeeklyMarkers) {
                map.put("SOLVED_TOTAL", c);
            } else if (upper.equals("EASY")) {
                map.put("SOLVED_EASY", c);
            } else if (upper.equals("MEDIUM")) {
                map.put("SOLVED_MEDIUM", c);
            } else if (upper.equals("HARD")) {
                map.put("SOLVED_HARD", c);
            }

            // SkillRack (PGP)
            else if (!hasWeeklyMarkers && upper.matches(".*(PROGRAMS\\s*SOLVED|^PROGRAMS$).*")) {
                map.put("PROGRAMS_SOLVED", c);
            } else if (!hasWeeklyMarkers && upper.matches(".*(CODE\\s*TESTS|^TESTS$).*")) {
                map.put("CODE_TESTS", c);
            } else if (!hasWeeklyMarkers && upper.matches(".*(CODE\\s*TRACKS|^TRACKS$).*")) {
                map.put("CODE_TRACKS", c);
            } else if (!hasWeeklyMarkers && upper.matches(".*(CODE\\s*TUTOR|^TUTOR$).*")) {
                map.put("CODE_TUTOR", c);
            } else if (upper.equals("DC") || upper.contains("DAILY CHALLENGE")) {
                map.put("DC", c);
            } else if (upper.equals("DT") || upper.contains("DAILY TEST")) {
                map.put("DT", c);
            } else if (!hasWeeklyMarkers && (upper.equals("APTITUDE") || upper.contains("APTITUDE SCORE"))) {
                map.put("APTITUDE_SCORE", c);
            } else if (!hasWeeklyMarkers && (upper.equals("POINTS") || upper.contains("TOTAL POINTS") || upper.contains("PGP POINTS"))) {
                map.put("TOTAL_POINTS", c);
            } else if (!hasWeeklyMarkers && (upper.contains("SKILLRACK RANK") || upper.equals("PGP RANK"))) {
                map.put("SKILLRACK_RANK", c);
            }

            // Weekly Assessment
            else if (hasWeeklyMarkers && (upper.equals("#") || upper.equals("RANK") || upper.contains("TEST RANK") || upper.contains("WEEKLY RANK"))) {
                map.put("WEEKLY_RANK", c);
            } else if (hasWeeklyMarkers && (upper.equals("SCORE") || upper.contains("TEST SCORE") || upper.contains("TOTAL SCORE"))) {
                map.put("WEEKLY_SCORE", c);
            } else if (upper.contains("(CODE)") || upper.contains("DAILY ASSESSMENT")) {
                map.put("WEEKLY_CODE", c);
            } else if (upper.contains("(MCQ)") || upper.contains("APTITUDE TEST")) {
                map.put("WEEKLY_MCQ", c);
            }

            // Digri, including legacy workbook headings
            else if (upper.matches(".*(DIGRI\\s*ID|DEGRE\\s*ID|DEGREID|DEGREE\\s*ID).*")) {
                map.put("DIGRI_ID", c);
            } else if (upper.matches(".*(ASSESSMENT\\s*NAME|TEST\\s*NAME).*")) {
                map.put("DIGRI_ASSESSMENT_NAME", c);
            } else if (upper.matches("^(ASSESSMENT|TEST)\\s*(SCORE|MARKS)$")) {
                map.put("DIGRI_SCORE", c);
                map.put("DIGRI_AVG", c);
            } else if (upper.matches(".*(DIGRI\\s*SOLVED|DEGRE\\s*SOLVED|DEGRE.*PROBLEMS).*")) {
                map.put("DIGRI_SOLVED", c);
            } else if (upper.matches(".*(DIGRI.*(SCORE|AVG|AVERAGE)|DEGRE.*(SCORE|AVG|AVERAGE)).*")) {
                map.put("DIGRI_AVG", c);
                if (upper.contains("SCORE") && !upper.contains("AVG") && !upper.contains("AVERAGE")) {
                    map.put("DIGRI_SCORE", c);
                }
            }

            // AtCoder
            else if (upper.matches(".*(AT\\s*CODER|ATCODER|\\bAC)\\s*(ID|USERNAME|HANDLE).*")) {
                map.put("ATCODER_ID", c);
            } else if (upper.matches(".*(AT\\s*CODER|ATCODER|\\bAC)\\s*(CONTEST\\s*)?RATING.*")) {
                map.put("ATCODER_RATING", c);
            } else if (upper.matches(".*(AT\\s*CODER|ATCODER|\\bAC)\\s*(PROBLEMS\\s*)?SOLVED.*")) {
                map.put("ATCODER_SOLVED", c);
            }

            // Codeforces
            else if (upper.matches(".*(CODE\\s*FORCES|CODEFORCES|\\bCF)\\s*(ID|USERNAME|HANDLE).*")) {
                map.put("CODEFORCES_ID", c);
            } else if (upper.matches(".*(CODE\\s*FORCES|CODEFORCES|\\bCF)\\s*(CONTEST\\s*)?RATING.*")) {
                map.put("CODEFORCES_RATING", c);
            } else if (upper.matches(".*(CODE\\s*FORCES|CODEFORCES|\\bCF)\\s*(PROBLEMS\\s*)?SOLVED.*")) {
                map.put("CODEFORCES_SOLVED", c);
            }
        }

        return map;
    }

    private List<Integer> findDigriAssessmentColumns(Row headerRow, Map<String, Integer> colMap, String sheetName, String sheetPlatform) {
        List<Integer> cols = new ArrayList<>();
        if (headerRow == null) return cols;

        String normalizedSheetName = sheetName == null ? "" : sheetName.toLowerCase(Locale.ROOT);
        boolean isDigriSheet = "Digri".equalsIgnoreCase(sheetPlatform)
                || normalizedSheetName.contains("digri")
                || normalizedSheetName.contains("degre")
                || normalizedSheetName.contains("degree");
        if (!isDigriSheet) {
            return cols;
        }

        Set<Integer> knownCols = new HashSet<>(colMap.values());
        Integer assessmentNameColumn = colMap.get("DIGRI_ASSESSMENT_NAME");

        // 1. Check for explicit assessment column headers
        for (Cell cell : headerRow) {
            int c = cell.getColumnIndex();
            String val = getCellString(cell).trim().toUpperCase();
            if (val.isEmpty()) continue;
            if (assessmentNameColumn != null && assessmentNameColumn == c) continue;

            if (val.matches(".*(ASSESSMENT|ASSMT|TEST|EXAM|LAB|TASK|CHALLENGE|MARKS)\\s*\\d*.*")
                    || val.matches("^[AT]\\s*\\d+$")) {
                if (!knownCols.contains(c) || val.contains("ASSESSMENT") || val.contains("ASSMT")) {
                    cols.add(c);
                }
            }
        }

        // 2. Fallback: use non-identity fields as marks on explicitly named Digri sheets.
        if (cols.isEmpty() && isDigriSheet) {
            for (Cell cell : headerRow) {
                int c = cell.getColumnIndex();
                if (knownCols.contains(c)) continue;

                String val = getCellString(cell).trim().toUpperCase();
                if (!val.isEmpty() && !val.equals("TOTAL") && !val.equals("AVERAGE") && !val.equals("S.NO")
                        && !val.equals("#") && !val.equals("SL NO") && !val.equals("GENDER")) {
                    cols.add(c);
                }
            }
        }

        return cols;
    }

    private String detectPlatformForSheet(String sheetName, Map<String, Integer> colMap) {
        String sn = sheetName.toLowerCase(Locale.ROOT);
        if (sn.contains("atcoder") || colMap.containsKey("ATCODER_RANK") || colMap.containsKey("ATCODER_RATING")
                || colMap.containsKey("ATCODER_ID") || colMap.containsKey("ATCODER_SOLVED")) {
            return "AtCoder";
        }
        if (sn.contains("codeforces") || colMap.containsKey("CODEFORCES_RANK") || colMap.containsKey("CODEFORCES_RATING")
                || colMap.containsKey("CODEFORCES_ID") || colMap.containsKey("CODEFORCES_SOLVED")) {
            return "Codeforces";
        }
        if (sn.contains("digri") || sn.contains("degre") || sn.contains("degree")
                || colMap.containsKey("DIGRI_AVG") || colMap.containsKey("DIGRI_ID") || colMap.containsKey("DIGRI_SCORE")) {
            return "Digri";
        }
        if (colMap.containsKey("WEEKLY_CODE") || colMap.containsKey("WEEKLY_MCQ")
                || colMap.containsKey("WEEKLY_SCORE") || sn.contains("ranking") || sn.contains("candidate") || sn.contains("assessment")) {
            return "Digri";
        }
        if (sn.contains("pgp") || sn.contains("skillrack") || colMap.containsKey("PROGRAMS_SOLVED")
                || colMap.containsKey("TOTAL_POINTS") || colMap.containsKey("SKILLRACK_RANK")
                || colMap.containsKey("DC") || colMap.containsKey("DT")) {
            return "SkillRack";
        }
        if (sn.contains("leetcode") || colMap.containsKey("LEETCODE_ID")
                || colMap.containsKey("CONTEST_RATING") || colMap.containsKey("GLOBAL_RANK")) {
            return "LeetCode";
        }
        return "Unknown";
    }

    /**
     * Resolves the student register number, including handling two-column layouts
     * where Column 1 is an application number (e.g. IC25BER...) and Column 2 is the actual roll number (25AD...).
     */
    private String extractValidRegisterNumber(Row row, Integer rollCol) {
        if (rollCol == null) return null;
        String val = getCleanStringValue(row, rollCol);
        if (val == null || val.isBlank()) return null;

        // Check if next column contains the real student roll number
        String nextVal = getCleanStringValue(row, rollCol + 1);
        if (nextVal != null && nextVal.trim().matches("^\\d{2}[A-Za-z]{2,4}\\d{2,4}.*")) {
            return nextVal.trim().toUpperCase();
        }

        String trimmed = val.trim().toUpperCase();
        if (trimmed.equals("ROLL NO") || trimmed.equals("REGISTER NO") || trimmed.equals("REG NO")
                || trimmed.equals("REGN NUMBER") || trimmed.equals("TOTAL") || trimmed.equals("AVERAGE")
                || trimmed.equals("S.NO") || trimmed.equals("#") || trimmed.length() < 3) {
            return null;
        }

        return trimmed;
    }

    private int determineAcademicYear(Integer explicitYear, String batch, String sheetName) {
        if (explicitYear != null && explicitYear >= 1 && explicitYear <= 4) {
            return explicitYear;
        }
        String combined = ((batch != null ? batch : "") + " " + (sheetName != null ? sheetName : "")).toLowerCase();
        if (combined.contains("2023-2027") || combined.contains("23-27") || combined.contains("iv year") || combined.contains("final year")) {
            return 4;
        }
        if (combined.contains("2024-2028") || combined.contains("24-28") || combined.contains("iii year") || combined.contains("pre-final")) {
            return 3;
        }
        if (combined.contains("2025-2029") || combined.contains("25-29") || combined.contains("ii year") || combined.contains("second year")) {
            return 2;
        }
        if (combined.contains("2026-2030") || combined.contains("26-30") || combined.contains("i year") || combined.contains("first year")) {
            return 1;
        }
        return 3; // sensible default
    }

    private String inferBatchFromSheet(String sheetName) {
        if (sheetName == null) return "2024-2028";
        String s = sheetName.toLowerCase();
        if (s.contains("23-27") || s.contains("2023")) return "2023-2027";
        if (s.contains("24-28") || s.contains("2024")) return "2024-2028";
        if (s.contains("25-29") || s.contains("2025")) return "2025-2029";
        if (s.contains("26-30") || s.contains("2026")) return "2026-2030";
        return "2024-2028";
    }

    private String normalizeDepartment(String dept) {
        if (dept == null || dept.isBlank()) return "CSE";
        String d = dept.toUpperCase().trim();
        if (d.equals("AI") || d.startsWith("AI ") || d.contains("AIDS") || d.contains("ARTIFICIAL INT") || d.contains("DATA SCIENCE")) return "AIDS";
        if (d.contains("AIML") || d.contains("MACHINE LEARNING")) return "AIML";
        if (d.contains("CCE") || d.contains("COMMUNICATION ENG")) return "CCE";
        if (d.contains("CSBS") || d.contains("BUSINESS")) return "CSBS";
        if (d.contains("CYS") || d.contains("CYBER")) return "CYS";
        if (d.contains("CSE") || d.contains("CSC") || d.contains("COMPUTER SCIENCE")) return "CSE";
        if (d.contains("ECE") || d.contains("ELECTRONICS")) return "ECE";
        if (d.contains("EEE") || d.contains("ELECTRICAL")) return "EEE";
        if (d.contains("IT") || d.contains("INFORMATION")) return "IT";
        if (d.contains("MECH") || d.contains("MECHANICAL")) return "MECH";
        return d.length() > 50 ? d.substring(0, 50) : d;
    }

    private String normalizeGender(String raw) {
        if (raw == null || raw.isBlank()) return "Male";
        String g = raw.trim().toUpperCase();
        if (g.startsWith("F") || g.contains("FEMALE") || g.contains("GIRL") || g.contains("WOMEN") || g.contains("WOMAN")) {
            return "Female";
        }
        return "Male";
    }

    private String extractSection(String rawDept, String rawSection) {
        if (rawSection != null && !rawSection.isBlank()) {
            String s = rawSection.trim();
            return s.length() > 10 ? s.substring(0, 10) : s;
        }
        if (rawDept != null && !rawDept.isBlank()) {
            String[] parts = rawDept.trim().split("\\s+");
            if (parts.length > 1) {
                String last = parts[parts.length - 1].trim();
                if (last.length() <= 2 && Character.isLetter(last.charAt(0))) {
                    return last;
                }
            }
        }
        return "A";
    }

    private String getCodeHeaderName(Row headerRow) {
        if (headerRow == null) return null;
        for (Cell cell : headerRow) {
            String name = getCellString(cell).trim();
            if (name.toUpperCase().contains("(CODE)")) {
                return name;
            }
        }
        return null;
    }

    private String extractTestName(String rawCodeHeader, String sheetName) {
        if (rawCodeHeader != null && !rawCodeHeader.isBlank()) {
            String clean = rawCodeHeader.replace("(CODE)", "").replace("- Score", "").replace("Score", "").trim();
            if (!clean.isBlank()) return clean;
        }
        if (sheetName != null && !sheetName.isBlank() && !sheetName.equalsIgnoreCase("Sheet1")) {
            return sheetName;
        }
        return "Weekly SkillRack Assessment";
    }

    private String getCleanStringValue(Row row, Integer colIndex) {
        if (colIndex == null) return null;
        Cell cell = row.getCell(colIndex);
        String val = getCellString(cell);
        return val.isBlank() ? null : val.trim();
    }

    private Integer getIntValue(Row row, Integer colIndex, Integer fallback) {
        if (colIndex == null) return fallback;
        Cell cell = row.getCell(colIndex);
        if (cell == null) return fallback;
        try {
            if (cell.getCellType() == CellType.NUMERIC) {
                return (int) Math.round(cell.getNumericCellValue());
            }
            String raw = getCellString(cell);
            if (raw == null || raw.isBlank()) return fallback;
            String s = raw.replaceAll("[^0-9.-]", "").trim();
            if (s.isEmpty() || "-".equals(s) || ".".equals(s) || "-.".equals(s)) {
                return fallback;
            }
            return (int) Math.round(Double.parseDouble(s));
        } catch (Exception ignored) {}
        return fallback;
    }

    private Long getLongValue(Row row, Integer colIndex, Long fallback) {
        if (colIndex == null) return fallback;
        Cell cell = row.getCell(colIndex);
        if (cell == null) return fallback;
        try {
            if (cell.getCellType() == CellType.NUMERIC) {
                return (long) Math.round(cell.getNumericCellValue());
            }
            String raw = getCellString(cell);
            if (raw == null || raw.isBlank()) return fallback;
            String s = raw.replaceAll("[^0-9.-]", "").trim();
            if (s.isEmpty() || "-".equals(s) || ".".equals(s) || "-.".equals(s)) {
                return fallback;
            }
            return (long) Math.round(Double.parseDouble(s));
        } catch (Exception ignored) {}
        return fallback;
    }

    private Long getPositiveLongValue(Row row, Integer colIndex, Long fallback) {
        Long value = getLongValue(row, colIndex, fallback);
        return value != null && value > 0 ? value : fallback;
    }

    private Integer firstColumn(Map<String, Integer> columns, String... keys) {
        for (String key : keys) {
            Integer column = columns.get(key);
            if (column != null) {
                return column;
            }
        }
        return null;
    }

    private BigDecimal getBigDecimalValue(Row row, Integer colIndex, BigDecimal fallback) {
        if (colIndex == null) return fallback;
        Cell cell = row.getCell(colIndex);
        if (cell == null) return fallback;
        try {
            if (cell.getCellType() == CellType.NUMERIC) {
                return BigDecimal.valueOf(cell.getNumericCellValue());
            }
            String raw = getCellString(cell);
            if (raw == null || raw.isBlank()) return fallback;
            String s = raw.replaceAll("[^0-9.-]", "").trim();
            if (s.isEmpty() || "-".equals(s) || ".".equals(s) || "-.".equals(s)) {
                return fallback;
            }
            return new BigDecimal(s);
        } catch (Exception ignored) {}
        return fallback;
    }

    private String getCellString(Cell cell) {
        if (cell == null) return "";
        try {
            return switch (cell.getCellType()) {
                case STRING -> cell.getStringCellValue().trim();
                case NUMERIC -> {
                    if (DateUtil.isCellDateFormatted(cell)) {
                        yield cell.getLocalDateTimeCellValue().toLocalDate().toString();
                    }
                    double d = cell.getNumericCellValue();
                    yield d == (long) d ? String.format("%d", (long) d) : String.valueOf(d);
                }
                case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
                case FORMULA -> {
                    try {
                        yield cell.getStringCellValue().trim();
                    } catch (Exception e) {
                        double d = cell.getNumericCellValue();
                        yield d == (long) d ? String.format("%d", (long) d) : String.valueOf(d);
                    }
                }
                default -> "";
            };
        } catch (Exception e) {
            return "";
        }
    }
}

package com.sece.leaderboard.util;

import java.util.Locale;

/**
 * Shared academic batch &lt;-&gt; academic year normalization helpers.
 */
public final class AcademicCohortUtils {

    public static final String DEFAULT_BATCH = "2024-2028";
    public static final int DEFAULT_ACADEMIC_YEAR = 3;

    private AcademicCohortUtils() {}

    public static String inferBatchFromAcademicYear(Integer academicYear) {
        if (academicYear == null) {
            return DEFAULT_BATCH;
        }
        return switch (academicYear) {
            case 1 -> "2026-2030";
            case 2 -> "2025-2029";
            case 3 -> "2024-2028";
            case 4 -> "2023-2027";
            default -> DEFAULT_BATCH;
        };
    }

    public static Integer inferAcademicYearFromBatch(String batch) {
        if (batch == null || batch.isBlank() || "All".equalsIgnoreCase(batch)) {
            return null;
        }
        String normalized = batch.toLowerCase(Locale.ROOT);
        if (normalized.contains("2023") || normalized.contains("23-27")) return 4;
        if (normalized.contains("2024") || normalized.contains("24-28")) return 3;
        if (normalized.contains("2025") || normalized.contains("25-29")) return 2;
        if (normalized.contains("2026") || normalized.contains("26-30")) return 1;
        return null;
    }

    public static String inferBatchFromSheetName(String sheetName) {
        if (sheetName == null || sheetName.isBlank()) {
            return DEFAULT_BATCH;
        }
        String normalized = sheetName.toLowerCase(Locale.ROOT);
        if (normalized.contains("23-27") || normalized.contains("2023")) return "2023-2027";
        if (normalized.contains("24-28") || normalized.contains("2024")) return "2024-2028";
        if (normalized.contains("25-29") || normalized.contains("2025")) return "2025-2029";
        if (normalized.contains("26-30") || normalized.contains("2026")) return "2026-2030";
        return DEFAULT_BATCH;
    }

    public static int inferAcademicYear(Integer explicitYear, String batch, String sheetName) {
        if (explicitYear != null && explicitYear >= 1 && explicitYear <= 4) {
            return explicitYear;
        }
        String combined = ((batch != null ? batch : "") + " " + (sheetName != null ? sheetName : ""))
                .toLowerCase(Locale.ROOT);
        if (combined.contains("2023-2027") || combined.contains("23-27")
                || combined.contains("iv year") || combined.contains("final year")) {
            return 4;
        }
        if (combined.contains("2024-2028") || combined.contains("24-28")
                || combined.contains("iii year") || combined.contains("pre-final")) {
            return 3;
        }
        if (combined.contains("2025-2029") || combined.contains("25-29")
                || combined.contains("ii year") || combined.contains("second year")) {
            return 2;
        }
        if (combined.contains("2026-2030") || combined.contains("26-30")
                || combined.contains("i year") || combined.contains("first year")) {
            return 1;
        }
        Integer fromBatch = inferAcademicYearFromBatch(batch);
        if (fromBatch != null) {
            return fromBatch;
        }
        Integer fromSheet = inferAcademicYearFromBatch(sheetName);
        return fromSheet != null ? fromSheet : DEFAULT_ACADEMIC_YEAR;
    }
}

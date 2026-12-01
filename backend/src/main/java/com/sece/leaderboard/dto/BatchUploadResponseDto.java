package com.sece.leaderboard.dto;

import java.util.List;

public record BatchUploadResponseDto(
        String weekId,
        int totalFilesProcessed,
        List<BatchUploadFileResultDto> results,
        boolean archiveRolloverOccurred,
        boolean duplicateWeek,
        boolean replacedExistingWeek,
        List<String> replacedPlatforms,
        List<String> replacedFiles
) {
    public BatchUploadResponseDto(
            String weekId,
            int totalFilesProcessed,
            List<BatchUploadFileResultDto> results,
            boolean archiveRolloverOccurred
    ) {
        this(weekId, totalFilesProcessed, results, archiveRolloverOccurred, false, false, List.of(), List.of());
    }
}

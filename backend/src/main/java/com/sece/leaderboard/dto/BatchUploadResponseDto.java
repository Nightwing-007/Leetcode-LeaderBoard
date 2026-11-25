package com.sece.leaderboard.dto;

import java.util.List;

public record BatchUploadResponseDto(
        String weekId,
        int totalFilesProcessed,
        List<BatchUploadFileResultDto> results,
        boolean archiveRolloverOccurred
) {}

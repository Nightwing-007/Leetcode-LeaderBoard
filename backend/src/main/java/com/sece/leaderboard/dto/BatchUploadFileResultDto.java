package com.sece.leaderboard.dto;

public record BatchUploadFileResultDto(
        String fileName,
        String detectedPlatform,
        int rowsProcessed,
        String status,
        String message
) {}

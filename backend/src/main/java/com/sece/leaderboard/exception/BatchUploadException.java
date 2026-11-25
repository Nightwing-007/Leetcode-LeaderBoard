package com.sece.leaderboard.exception;

import com.sece.leaderboard.dto.BatchUploadResponseDto;

public class BatchUploadException extends RuntimeException {
    private final BatchUploadResponseDto response;

    public BatchUploadException(String message, BatchUploadResponseDto response, Throwable cause) {
        super(message, cause);
        this.response = response;
    }

    public BatchUploadResponseDto getResponse() {
        return response;
    }
}

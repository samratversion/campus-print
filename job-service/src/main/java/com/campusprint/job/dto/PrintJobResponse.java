package com.campusprint.job.dto;

import com.campusprint.job.entity.PrintJob;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PrintJobResponse(
        UUID id,
        String studentId,
        String fileName,
        int pageCount,
        int copies,
        boolean isColor,
        BigDecimal totalCost,
        Instant createdAt
) {
    public static PrintJobResponse from(PrintJob entity) {
        return new PrintJobResponse(
                entity.getId(),
                entity.getStudentId(),
                entity.getFileName(),
                entity.getPageCount(),
                entity.getCopies(),
                entity.isColor(),
                entity.getTotalCost(),
                entity.getCreatedAt()
        );
    }
}

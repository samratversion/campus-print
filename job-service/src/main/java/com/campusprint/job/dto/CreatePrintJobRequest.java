package com.campusprint.job.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreatePrintJobRequest(
        @NotBlank(message = "File name is required")
        @Size(max = 255, message = "File name must not exceed 255 characters")
        String fileName,

        @Min(value = 1, message = "Page count must be at least 1")
        @Max(value = 2000, message = "Page count cannot exceed 2000")
        int pageCount,

        @Min(value = 1, message = "Copies must be at least 1")
        @Max(value = 100, message = "Copies cannot exceed 100")
        int copies,

        boolean isColor
) {
}

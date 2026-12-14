package com.campusprint.job.controller;

import com.campusprint.job.dto.CreatePrintJobRequest;
import com.campusprint.job.dto.PrintJobResponse;
import com.campusprint.job.service.PrintJobService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/jobs")
@Tag(name = "Print Jobs", description = "Submit and track student print jobs")
@SecurityRequirement(name = "bearerAuth")
public class PrintJobController {

    private final PrintJobService printJobService;

    public PrintJobController(PrintJobService printJobService) {
        this.printJobService = printJobService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit a new print job", description = "Calculates job cost, saves to job_db, and publishes PrintJobCreatedEvent to Kafka")
    public PrintJobResponse createJob(
            @Valid @RequestBody CreatePrintJobRequest request,
            Authentication authentication,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId
    ) {
        String studentId = resolveStudentId(authentication, headerUserId);
        return printJobService.createJob(studentId, request);
    }

    @GetMapping("/my")
    @Operation(summary = "List my print jobs", description = "Returns all print jobs submitted by the authenticated student")
    public List<PrintJobResponse> getMyJobs(
            Authentication authentication,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId
    ) {
        String studentId = resolveStudentId(authentication, headerUserId);
        return printJobService.getJobsForStudent(studentId);
    }

    private String resolveStudentId(Authentication authentication, String headerUserId) {
        if (authentication != null && authentication.getName() != null && !authentication.getName().isBlank()) {
            return authentication.getName();
        }
        return headerUserId;
    }
}

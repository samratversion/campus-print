package com.campusprint.queue.controller;

import com.campusprint.queue.dto.QueueEntryResponse;
import com.campusprint.queue.dto.UpdateQueueStatusRequest;
import com.campusprint.queue.dto.WaitTimeResponse;
import com.campusprint.queue.service.QueueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/queue")
@Tag(name = "Print Queue", description = "Live wait-time lookup and shopkeeper queue management")
public class QueueController {

    private final QueueService queueService;

    public QueueController(QueueService queueService) {
        this.queueService = queueService;
    }

    @GetMapping("/wait-time")
    @Operation(summary = "Get estimated queue wait time", description = "Reads live wait time from Redis cache or falls back to PostgreSQL on cache miss")
    public WaitTimeResponse getWaitTime() {
        return queueService.getWaitTime();
    }

    @GetMapping("/active")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get active print queue", description = "Returns ordered list of QUEUED and PRINTING entries for shopkeepers")
    public List<QueueEntryResponse> getActiveQueue() {
        return queueService.getActiveQueue();
    }

    @PatchMapping("/{token}/status")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Update queue entry status", description = "Transitions token across QUEUED -> PRINTING -> READY -> COLLECTED and refreshes Redis cache")
    public QueueEntryResponse updateStatus(
            @PathVariable("token") String token,
            @Valid @RequestBody UpdateQueueStatusRequest request
    ) {
        return queueService.updateStatus(token, request.status());
    }
}

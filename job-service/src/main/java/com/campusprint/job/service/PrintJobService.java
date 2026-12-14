package com.campusprint.job.service;

import com.campusprint.job.dto.CreatePrintJobRequest;
import com.campusprint.job.dto.PrintJobResponse;
import com.campusprint.job.entity.PrintJob;
import com.campusprint.job.event.PrintJobCreatedEvent;
import com.campusprint.job.exception.EventPublishingException;
import com.campusprint.job.repository.PrintJobRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class PrintJobService {

    private static final Logger log = LoggerFactory.getLogger(PrintJobService.class);

    public static final BigDecimal BW_RATE_PER_PAGE = new BigDecimal("2.00");
    public static final BigDecimal COLOR_RATE_PER_PAGE = new BigDecimal("10.00");

    private final PrintJobRepository printJobRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String printJobsTopic;

    public PrintJobService(
            PrintJobRepository printJobRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${campusprint.kafka.topics.print-jobs:print-jobs}") String printJobsTopic
    ) {
        this.printJobRepository = printJobRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.printJobsTopic = printJobsTopic;
    }

    @Transactional
    public PrintJobResponse createJob(String studentId, CreatePrintJobRequest request) {
        if (studentId == null || studentId.isBlank()) {
            throw new IllegalArgumentException("Authenticated student ID is required");
        }

        BigDecimal totalCost = calculateTotalCost(request.pageCount(), request.copies(), request.isColor());
        PrintJob job = new PrintJob(
                studentId.trim(),
                request.fileName().trim(),
                request.pageCount(),
                request.copies(),
                request.isColor(),
                totalCost
        );

        PrintJob savedJob = printJobRepository.save(job);
        publishPrintJobCreatedEvent(savedJob);

        return PrintJobResponse.from(savedJob);
    }

    @Transactional(readOnly = true)
    public List<PrintJobResponse> getJobsForStudent(String studentId) {
        if (studentId == null || studentId.isBlank()) {
            throw new IllegalArgumentException("Authenticated student ID is required");
        }
        return printJobRepository.findByStudentIdOrderByCreatedAtDesc(studentId.trim())
                .stream()
                .map(PrintJobResponse::from)
                .toList();
    }

    public BigDecimal calculateTotalCost(int pageCount, int copies, boolean isColor) {
        if (pageCount < 1 || copies < 1) {
            throw new IllegalArgumentException("Page count and copies must be positive");
        }
        BigDecimal rate = isColor ? COLOR_RATE_PER_PAGE : BW_RATE_PER_PAGE;
        return rate
                .multiply(BigDecimal.valueOf(pageCount))
                .multiply(BigDecimal.valueOf(copies))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private void publishPrintJobCreatedEvent(PrintJob job) {
        PrintJobCreatedEvent event = new PrintJobCreatedEvent(
                job.getId(),
                job.getStudentId(),
                job.getFileName(),
                job.getPageCount(),
                job.getCopies(),
                job.isColor(),
                job.getTotalCost(),
                job.getCreatedAt()
        );
        try {
            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(printJobsTopic, job.getId().toString(), payload);
            log.info("Published PrintJobCreatedEvent for jobId={} to topic={}", job.getId(), printJobsTopic);
        } catch (JsonProcessingException ex) {
            throw new EventPublishingException("Failed to serialize PrintJobCreatedEvent", ex);
        }
    }
}

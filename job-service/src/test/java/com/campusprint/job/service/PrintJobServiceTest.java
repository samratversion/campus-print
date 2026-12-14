package com.campusprint.job.service;

import com.campusprint.job.dto.CreatePrintJobRequest;
import com.campusprint.job.dto.PrintJobResponse;
import com.campusprint.job.entity.PrintJob;
import com.campusprint.job.event.PrintJobCreatedEvent;
import com.campusprint.job.exception.EventPublishingException;
import com.campusprint.job.repository.PrintJobRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PrintJobServiceTest {

    @Mock
    private PrintJobRepository printJobRepository;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    private ObjectMapper objectMapper;
    private PrintJobService printJobService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        printJobService = new PrintJobService(printJobRepository, kafkaTemplate, objectMapper, "print-jobs");
    }

    @Test
    void calculateTotalCost_bwJob_calculatesTwoRupeesPerPagePerCopy() {
        BigDecimal cost = printJobService.calculateTotalCost(15, 2, false);

        assertThat(cost).isEqualByComparingTo("60.00");
    }

    @Test
    void calculateTotalCost_colorJob_calculatesTenRupeesPerPagePerCopy() {
        BigDecimal cost = printJobService.calculateTotalCost(12, 3, true);

        assertThat(cost).isEqualByComparingTo("360.00");
    }

    @Test
    void createJob_validRequest_savesEntityAndPublishesKafkaEvent() throws Exception {
        CreatePrintJobRequest request = new CreatePrintJobRequest("os-lab-report.pdf", 10, 2, true);
        UUID generatedId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-13T10:00:00Z");

        when(printJobRepository.save(any(PrintJob.class))).thenAnswer(invocation -> {
            PrintJob job = invocation.getArgument(0);
            job.setId(generatedId);
            job.setCreatedAt(createdAt);
            return job;
        });

        PrintJobResponse response = printJobService.createJob("student1", request);

        assertThat(response.id()).isEqualTo(generatedId);
        assertThat(response.studentId()).isEqualTo("student1");
        assertThat(response.fileName()).isEqualTo("os-lab-report.pdf");
        assertThat(response.totalCost()).isEqualByComparingTo("200.00");

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate).send(eq("print-jobs"), eq(generatedId.toString()), payloadCaptor.capture());

        PrintJobCreatedEvent event = objectMapper.readValue(payloadCaptor.getValue(), PrintJobCreatedEvent.class);
        assertThat(event.jobId()).isEqualTo(generatedId);
        assertThat(event.studentId()).isEqualTo("student1");
        assertThat(event.pageCount()).isEqualTo(10);
        assertThat(event.copies()).isEqualTo(2);
        assertThat(event.isColor()).isTrue();
        assertThat(event.totalCost()).isEqualByComparingTo("200.00");
    }

    @Test
    void createJob_blankStudentId_throwsExceptionWithoutSavingOrPublishing() {
        CreatePrintJobRequest request = new CreatePrintJobRequest("notes.pdf", 5, 1, false);

        assertThatThrownBy(() -> printJobService.createJob("   ", request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("student ID");

        verify(printJobRepository, never()).save(any());
        verify(kafkaTemplate, never()).send(any(), any(), any());
    }

    @Test
    void createJob_jsonSerializationFails_throwsEventPublishingException() throws Exception {
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        PrintJobService serviceWithFailingMapper =
                new PrintJobService(printJobRepository, kafkaTemplate, failingMapper, "print-jobs");

        when(printJobRepository.save(any(PrintJob.class))).thenAnswer(invocation -> {
            PrintJob job = invocation.getArgument(0);
            job.setId(UUID.randomUUID());
            return job;
        });
        when(failingMapper.writeValueAsString(any())).thenThrow(new JsonProcessingException("boom") {});

        CreatePrintJobRequest request = new CreatePrintJobRequest("resume.pdf", 2, 1, false);

        assertThatThrownBy(() -> serviceWithFailingMapper.createJob("student1", request))
                .isInstanceOf(EventPublishingException.class);
        verify(kafkaTemplate, never()).send(any(), any(), any());
    }

    @Test
    void getJobsForStudent_returnsMappedResponsesInOrder() {
        PrintJob first = new PrintJob("student1", "lab1.pdf", 5, 1, false, new BigDecimal("10.00"));
        first.setId(UUID.randomUUID());
        PrintJob second = new PrintJob("student1", "lab2.pdf", 3, 2, true, new BigDecimal("60.00"));
        second.setId(UUID.randomUUID());

        when(printJobRepository.findByStudentIdOrderByCreatedAtDesc("student1"))
                .thenReturn(List.of(second, first));

        List<PrintJobResponse> jobs = printJobService.getJobsForStudent("student1");

        assertThat(jobs).hasSize(2);
        assertThat(jobs.get(0).fileName()).isEqualTo("lab2.pdf");
        assertThat(jobs.get(1).fileName()).isEqualTo("lab1.pdf");
    }
}

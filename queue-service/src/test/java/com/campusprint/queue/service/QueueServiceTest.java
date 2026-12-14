package com.campusprint.queue.service;

import com.campusprint.queue.dto.QueueEntryResponse;
import com.campusprint.queue.dto.WaitTimeResponse;
import com.campusprint.queue.entity.QueueEntry;
import com.campusprint.queue.entity.QueueStatus;
import com.campusprint.queue.event.PrintJobCreatedEvent;
import com.campusprint.queue.exception.InvalidStateTransitionException;
import com.campusprint.queue.exception.QueueEntryNotFoundException;
import com.campusprint.queue.repository.QueueEntryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QueueServiceTest {

    @Mock
    private QueueEntryRepository queueEntryRepository;

    @Mock
    private QueueWaitTimeCacheService waitTimeCacheService;

    private QueueService queueService;

    @BeforeEach
    void setUp() {
        queueService = new QueueService(queueEntryRepository, waitTimeCacheService, 10);
    }

    @Test
    void enqueuePrintJob_newJob_assignsSequentialTokenSavesAndRefreshesCache() {
        UUID jobId = UUID.randomUUID();
        PrintJobCreatedEvent event = new PrintJobCreatedEvent(
                jobId, "student1", "algorithms.pdf", 12, 2, false, new BigDecimal("48.00"), Instant.now()
        );

        when(queueEntryRepository.existsByJobId(jobId)).thenReturn(false);
        when(queueEntryRepository.findMaxTokenSequence()).thenReturn(100);
        when(queueEntryRepository.save(any(QueueEntry.class))).thenAnswer(invocation -> {
            QueueEntry entry = invocation.getArgument(0);
            entry.setId(UUID.randomUUID());
            entry.setVersion(0L);
            return entry;
        });
        QueueEntry activeEntry = new QueueEntry(jobId, "T-101", QueueStatus.QUEUED, 24);
        when(queueEntryRepository.findByStatusInOrderByCreatedAtAsc(anyCollection()))
                .thenReturn(List.of(activeEntry));

        QueueEntryResponse response = queueService.enqueuePrintJob(event);

        assertThat(response.tokenNumber()).isEqualTo("T-101");
        assertThat(response.status()).isEqualTo(QueueStatus.QUEUED);
        assertThat(response.pageLoad()).isEqualTo(24);

        ArgumentCaptor<WaitTimeResponse> cacheCaptor = ArgumentCaptor.forClass(WaitTimeResponse.class);
        verify(waitTimeCacheService).cacheWaitTime(cacheCaptor.capture());
        assertThat(cacheCaptor.getValue().totalPendingPages()).isEqualTo(24);
        assertThat(cacheCaptor.getValue().estimatedWaitMinutes()).isEqualTo(3);
    }

    @Test
    void enqueuePrintJob_duplicateJobId_skipsDuplicateInsert() {
        UUID jobId = UUID.randomUUID();
        PrintJobCreatedEvent event = new PrintJobCreatedEvent(
                jobId, "student1", "notes.pdf", 5, 1, false, new BigDecimal("10.00"), Instant.now()
        );
        QueueEntry existing = new QueueEntry(jobId, "T-101", QueueStatus.QUEUED, 5);
        existing.setId(UUID.randomUUID());

        when(queueEntryRepository.existsByJobId(jobId)).thenReturn(true);
        when(queueEntryRepository.findByStatusInOrderByCreatedAtAsc(anyCollection()))
                .thenReturn(List.of(existing));

        QueueEntryResponse response = queueService.enqueuePrintJob(event);

        assertThat(response.tokenNumber()).isEqualTo("T-101");
        verify(queueEntryRepository, never()).save(any());
        verify(waitTimeCacheService, never()).cacheWaitTime(any());
    }

    @Test
    void getWaitTime_cacheHit_returnsCachedResponseWithoutQueryingDb() {
        WaitTimeResponse cached = new WaitTimeResponse(2, 35, 4, "DATABASE", Instant.now());
        when(waitTimeCacheService.getCachedWaitTime()).thenReturn(Optional.of(cached));

        WaitTimeResponse result = queueService.getWaitTime();

        assertThat(result.estimatedWaitMinutes()).isEqualTo(4);
        assertThat(result.totalPendingPages()).isEqualTo(35);
        assertThat(result.source()).isEqualTo("REDIS_CACHE");
        verify(queueEntryRepository, never()).findByStatusInOrderByCreatedAtAsc(anyCollection());
    }

    @Test
    void getWaitTime_cacheMiss_computesFromDbAndRepopulatesRedis() {
        when(waitTimeCacheService.getCachedWaitTime()).thenReturn(Optional.empty());
        QueueEntry entry1 = new QueueEntry(UUID.randomUUID(), "T-101", QueueStatus.PRINTING, 15);
        QueueEntry entry2 = new QueueEntry(UUID.randomUUID(), "T-102", QueueStatus.QUEUED, 10);
        when(queueEntryRepository.findByStatusInOrderByCreatedAtAsc(anyCollection()))
                .thenReturn(List.of(entry1, entry2));

        WaitTimeResponse result = queueService.getWaitTime();

        assertThat(result.activeJobsCount()).isEqualTo(2);
        assertThat(result.totalPendingPages()).isEqualTo(25);
        assertThat(result.estimatedWaitMinutes()).isEqualTo(3);
        assertThat(result.source()).isEqualTo("DATABASE");
        verify(waitTimeCacheService).cacheWaitTime(result);
    }

    @Test
    void updateStatus_validTransition_updatesStatusAndRefreshesRedisCache() {
        QueueEntry entry = new QueueEntry(UUID.randomUUID(), "T-101", QueueStatus.QUEUED, 20);
        entry.setId(UUID.randomUUID());
        entry.setVersion(1L);

        when(queueEntryRepository.findByTokenNumber("T-101")).thenReturn(Optional.of(entry));
        when(queueEntryRepository.save(entry)).thenReturn(entry);
        when(queueEntryRepository.findByStatusInOrderByCreatedAtAsc(anyCollection()))
                .thenReturn(List.of(entry));

        QueueEntryResponse updated = queueService.updateStatus("t-101", QueueStatus.PRINTING);

        assertThat(updated.status()).isEqualTo(QueueStatus.PRINTING);
        verify(queueEntryRepository).save(entry);
        verify(waitTimeCacheService).cacheWaitTime(any(WaitTimeResponse.class));
    }

    @Test
    void updateStatus_invalidTransition_throwsInvalidStateTransitionException() {
        QueueEntry entry = new QueueEntry(UUID.randomUUID(), "T-101", QueueStatus.QUEUED, 20);
        when(queueEntryRepository.findByTokenNumber("T-101")).thenReturn(Optional.of(entry));

        assertThatThrownBy(() -> queueService.updateStatus("T-101", QueueStatus.COLLECTED))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("QUEUED -> COLLECTED");

        verify(queueEntryRepository, never()).save(any());
    }

    @Test
    void updateStatus_unknownToken_throwsQueueEntryNotFoundException() {
        when(queueEntryRepository.findByTokenNumber("T-999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queueService.updateStatus("T-999", QueueStatus.PRINTING))
                .isInstanceOf(QueueEntryNotFoundException.class)
                .hasMessageContaining("T-999");
    }
}

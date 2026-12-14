package com.campusprint.queue.service;

import com.campusprint.queue.dto.QueueEntryResponse;
import com.campusprint.queue.dto.WaitTimeResponse;
import com.campusprint.queue.entity.QueueEntry;
import com.campusprint.queue.entity.QueueStatus;
import com.campusprint.queue.event.PrintJobCreatedEvent;
import com.campusprint.queue.exception.InvalidStateTransitionException;
import com.campusprint.queue.exception.QueueEntryNotFoundException;
import com.campusprint.queue.repository.QueueEntryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class QueueService {

    private static final Logger log = LoggerFactory.getLogger(QueueService.class);
    private static final List<QueueStatus> ACTIVE_STATUSES = List.of(QueueStatus.QUEUED, QueueStatus.PRINTING);
    private static final String TOKEN_PREFIX = "T-";

    private final QueueEntryRepository queueEntryRepository;
    private final QueueWaitTimeCacheService waitTimeCacheService;
    private final int pagesPerMinute;

    public QueueService(
            QueueEntryRepository queueEntryRepository,
            QueueWaitTimeCacheService waitTimeCacheService,
            @Value("${campusprint.queue.pages-per-minute:10}") int pagesPerMinute
    ) {
        this.queueEntryRepository = queueEntryRepository;
        this.waitTimeCacheService = waitTimeCacheService;
        this.pagesPerMinute = Math.max(1, pagesPerMinute);
    }

    @Transactional
    public QueueEntryResponse enqueuePrintJob(PrintJobCreatedEvent event) {
        if (event == null || event.jobId() == null) {
            throw new IllegalArgumentException("PrintJobCreatedEvent and jobId must not be null");
        }
        if (queueEntryRepository.existsByJobId(event.jobId())) {
            log.info("Skipping duplicate Kafka event for already-queued jobId={}", event.jobId());
            return queueEntryRepository.findByStatusInOrderByCreatedAtAsc(ACTIVE_STATUSES).stream()
                    .filter(entry -> event.jobId().equals(entry.getJobId()))
                    .findFirst()
                    .map(QueueEntryResponse::from)
                    .orElse(null);
        }

        int pageLoad = Math.max(1, event.pageCount() * event.copies());
        String tokenNumber = allocateNextToken();

        QueueEntry entry = new QueueEntry(event.jobId(), tokenNumber, QueueStatus.QUEUED, pageLoad);
        QueueEntry saved = queueEntryRepository.save(entry);
        log.info("Enqueued jobId={} with token={} and pageLoad={}", saved.getJobId(), saved.getTokenNumber(), pageLoad);

        refreshWaitTimeCache();
        return QueueEntryResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public WaitTimeResponse getWaitTime() {
        Optional<WaitTimeResponse> cached = waitTimeCacheService.getCachedWaitTime();
        if (cached.isPresent()) {
            return cached.get().withSource("REDIS_CACHE");
        }
        WaitTimeResponse computed = computeWaitTimeFromDatabase();
        waitTimeCacheService.cacheWaitTime(computed);
        return computed;
    }

    @Transactional(readOnly = true)
    public List<QueueEntryResponse> getActiveQueue() {
        return queueEntryRepository.findByStatusInOrderByCreatedAtAsc(ACTIVE_STATUSES)
                .stream()
                .map(QueueEntryResponse::from)
                .toList();
    }

    @Transactional
    public QueueEntryResponse updateStatus(String tokenNumber, QueueStatus targetStatus) {
        if (tokenNumber == null || tokenNumber.isBlank()) {
            throw new IllegalArgumentException("Token number is required");
        }
        String normalizedToken = tokenNumber.trim().toUpperCase();

        QueueEntry entry = queueEntryRepository.findByTokenNumber(normalizedToken)
                .orElseThrow(() -> new QueueEntryNotFoundException(normalizedToken));

        if (!entry.getStatus().canTransitionTo(targetStatus)) {
            throw new InvalidStateTransitionException(
                    "Invalid status transition for token " + normalizedToken
                            + ": " + entry.getStatus() + " -> " + targetStatus
            );
        }

        entry.setStatus(targetStatus);
        entry.setUpdatedAt(Instant.now());
        QueueEntry saved = queueEntryRepository.save(entry);

        refreshWaitTimeCache();
        return QueueEntryResponse.from(saved);
    }

    private synchronized String allocateNextToken() {
        int currentMax = queueEntryRepository.findMaxTokenSequence();
        return TOKEN_PREFIX + (currentMax + 1);
    }

    private WaitTimeResponse refreshWaitTimeCache() {
        WaitTimeResponse computed = computeWaitTimeFromDatabase();
        waitTimeCacheService.cacheWaitTime(computed);
        return computed;
    }

    private WaitTimeResponse computeWaitTimeFromDatabase() {
        List<QueueEntry> activeEntries = queueEntryRepository.findByStatusInOrderByCreatedAtAsc(ACTIVE_STATUSES);
        int totalPendingPages = activeEntries.stream()
                .mapToInt(QueueEntry::getPageLoad)
                .sum();
        int estimatedMinutes = totalPendingPages == 0
                ? 0
                : (int) Math.ceil((double) totalPendingPages / pagesPerMinute);

        return new WaitTimeResponse(
                activeEntries.size(),
                totalPendingPages,
                estimatedMinutes,
                "DATABASE",
                Instant.now()
        );
    }
}

package com.campusprint.queue.repository;

import com.campusprint.queue.entity.QueueEntry;
import com.campusprint.queue.entity.QueueStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QueueEntryRepository extends JpaRepository<QueueEntry, UUID> {

    boolean existsByJobId(UUID jobId);

    Optional<QueueEntry> findByTokenNumber(String tokenNumber);

    List<QueueEntry> findByStatusInOrderByCreatedAtAsc(Collection<QueueStatus> statuses);

    @Query(
            value = "SELECT COALESCE(MAX(CAST(SUBSTRING(token_number, 3) AS INTEGER)), 100) FROM queue_entries",
            nativeQuery = true
    )
    int findMaxTokenSequence();
}

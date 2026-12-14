package com.campusprint.job.repository;

import com.campusprint.job.entity.PrintJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PrintJobRepository extends JpaRepository<PrintJob, UUID> {

    List<PrintJob> findByStudentIdOrderByCreatedAtDesc(String studentId);
}

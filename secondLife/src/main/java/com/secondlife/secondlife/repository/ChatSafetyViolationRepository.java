package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.ChatSafetyViolation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ChatSafetyViolationRepository
        extends JpaRepository<ChatSafetyViolation, UUID>, JpaSpecificationExecutor<ChatSafetyViolation> {

    long countByCreatedAtAfter(Instant since);

    @Query("SELECT v.violationCode, COUNT(v) FROM ChatSafetyViolation v GROUP BY v.violationCode")
    List<Object[]> countGroupedByViolationCode();
}

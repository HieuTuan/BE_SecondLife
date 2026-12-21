package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.BuyerAbuseEvent;
import com.secondlife.secondlife.enums.BuyerAbuseEventType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

@Repository
public interface BuyerAbuseEventRepository extends JpaRepository<BuyerAbuseEvent, UUID> {

    Page<BuyerAbuseEvent> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    @Query("""
            SELECT COUNT(e) FROM BuyerAbuseEvent e
            WHERE e.userId = :userId
              AND e.eventType IN :eventTypes
              AND e.createdAt >= :since
            """)
    long countRecentEvents(
            @Param("userId") UUID userId,
            @Param("eventTypes") Collection<BuyerAbuseEventType> eventTypes,
            @Param("since") Instant since);

    boolean existsByUserIdAndEventTypeAndReferenceId(
            UUID userId,
            BuyerAbuseEventType eventType,
            UUID referenceId);
}

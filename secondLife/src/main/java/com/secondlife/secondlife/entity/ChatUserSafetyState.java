package com.secondlife.secondlife.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "chat_user_safety_states")
@Getter
@Setter
@NoArgsConstructor
public class ChatUserSafetyState {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "recent_violation_count", nullable = false)
    private int recentViolationCount = 0;

    @Column(name = "window_started_at")
    private Instant windowStartedAt;

    @Column(name = "muted_until")
    private Instant mutedUntil;

    @Column(name = "total_violations", nullable = false)
    private int totalViolations = 0;

    @Column(name = "last_violation_at")
    private Instant lastViolationAt;

    @Column(name = "last_violation_code", length = 60)
    private String lastViolationCode;

    @Column(name = "unmuted_by")
    private UUID unmutedBy;

    @Column(name = "unmuted_at")
    private Instant unmutedAt;

    @Column(name = "unmute_reason", columnDefinition = "TEXT")
    private String unmuteReason;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}

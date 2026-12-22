package com.secondlife.secondlife.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "chat_safety_violations")
@Getter
@Setter
@NoArgsConstructor
public class ChatSafetyViolation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "room_id", nullable = false)
    private UUID roomId;

    @Column(name = "post_id")
    private UUID postId;

    @Column(name = "sender_id", nullable = false)
    private UUID senderId;

    @Column(name = "violation_code", nullable = false, length = 60)
    private String violationCode;

    @Column(name = "rule_label", nullable = false, length = 160)
    private String ruleLabel;

    @Column(name = "original_excerpt", nullable = false, columnDefinition = "TEXT")
    private String originalExcerpt;

    @Column(name = "normalized_excerpt", columnDefinition = "TEXT")
    private String normalizedExcerpt;

    @Column(name = "detected_pattern", length = 200)
    private String detectedPattern;

    @Column(name = "strike_number", nullable = false)
    private int strikeNumber = 1;

    @Column(name = "muted_until")
    private Instant mutedUntil;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}

package com.secondlife.secondlife.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "chat_safety_policies")
@Getter
@Setter
@NoArgsConstructor
public class ChatSafetyPolicy {

    public static final String DEFAULT_KEY = "DEFAULT";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "policy_key", nullable = false, unique = true, length = 40)
    private String policyKey = DEFAULT_KEY;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "max_strikes_before_mute", nullable = false)
    private int maxStrikesBeforeMute = 3;

    @Column(name = "strike_window_minutes", nullable = false)
    private int strikeWindowMinutes = 60;

    @Column(name = "mute_duration_minutes", nullable = false)
    private int muteDurationMinutes = 15;

    @Column(name = "split_message_check_enabled", nullable = false)
    private boolean splitMessageCheckEnabled = true;

    @Column(name = "split_message_history_count", nullable = false)
    private int splitMessageHistoryCount = 4;

    @Column(name = "split_message_window_minutes", nullable = false)
    private int splitMessageWindowMinutes = 5;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}

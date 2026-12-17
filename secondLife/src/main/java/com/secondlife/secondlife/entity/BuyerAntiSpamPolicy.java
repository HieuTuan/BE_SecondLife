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
@Table(name = "buyer_anti_spam_policies")
@Getter
@Setter
@NoArgsConstructor
public class BuyerAntiSpamPolicy {

    public static final String DEFAULT_KEY = "DEFAULT";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "policy_key", nullable = false, unique = true, length = 40)
    private String policyKey = DEFAULT_KEY;

    @Column(name = "max_pending_bank_transfer_orders", nullable = false)
    private int maxPendingBankTransferOrders = 2;

    @Column(name = "max_unpaid_inspection_requests", nullable = false)
    private int maxUnpaidInspectionRequests = 3;

    @Column(name = "max_unpaid_accepted_negotiations", nullable = false)
    private int maxUnpaidAcceptedNegotiations = 3;

    @Column(name = "rate_limit_max_actions", nullable = false)
    private int rateLimitMaxActions = 10;

    @Column(name = "rate_limit_window_minutes", nullable = false)
    private int rateLimitWindowMinutes = 10;

    @Column(name = "cooldown_violation_threshold", nullable = false)
    private int cooldownViolationThreshold = 3;

    @Column(name = "cooldown_window_hours", nullable = false)
    private int cooldownWindowHours = 24;

    @Column(name = "cooldown_duration_hours", nullable = false)
    private int cooldownDurationHours = 24;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}

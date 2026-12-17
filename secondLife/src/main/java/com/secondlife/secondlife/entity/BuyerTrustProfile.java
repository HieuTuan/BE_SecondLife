package com.secondlife.secondlife.entity;

import com.secondlife.secondlife.enums.BuyerRiskLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "buyer_trust_profiles")
@Getter
@Setter
@NoArgsConstructor
public class BuyerTrustProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "trust_score", nullable = false)
    private int trustScore = 100;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", nullable = false, length = 20)
    private BuyerRiskLevel riskLevel = BuyerRiskLevel.NORMAL;

    @Column(name = "fraud_flagged", nullable = false)
    private boolean fraudFlagged = false;

    @Column(name = "consecutive_violations", nullable = false)
    private int consecutiveViolations = 0;

    @Column(name = "total_payment_expirations", nullable = false)
    private int totalPaymentExpirations = 0;

    @Column(name = "total_completed_orders", nullable = false)
    private int totalCompletedOrders = 0;

    @Column(name = "cooldown_until")
    private Instant cooldownUntil;

    @Column(name = "cooldown_reason", columnDefinition = "TEXT")
    private String cooldownReason;

    @Column(name = "last_violation_at")
    private Instant lastViolationAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public boolean isCooldownActive(Instant now) {
        return cooldownUntil != null && cooldownUntil.isAfter(now);
    }
}

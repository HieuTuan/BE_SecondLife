package com.secondlife.secondlife.entity;

import com.secondlife.secondlife.enums.DepositStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "deposit_requests")
@Getter
@Setter
public class DepositRequest {
    @Column(unique=true) private UUID orderId;
    private Instant expiresAt;
    @Column(nullable=false,precision=18,scale=2) private BigDecimal receivedAmount = BigDecimal.ZERO;
    @Column(nullable=false,precision=18,scale=2) private BigDecimal allocatedAmount = BigDecimal.ZERO;
    @Column(nullable=false,precision=18,scale=2) private BigDecimal walletCreditedAmount = BigDecimal.ZERO;
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, unique = true)
    private String code; // e.g. SL123456

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DepositStatus status = DepositStatus.PENDING;

    @Column(name = "sepay_transaction_id")
    private Long sepayTransactionId; // to prevent duplicate webhooks

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }
}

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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_profit_sweeps")
@Getter
@Setter
@NoArgsConstructor
public class PlatformProfitSweep {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "sweep_code", nullable = false, unique = true, length = 40)
    private String sweepCode;

    @Column(name = "from_source_account_id", nullable = false)
    private UUID fromSourceAccountId;

    @Column(name = "to_source_account_id", nullable = false)
    private UUID toSourceAccountId;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 10)
    private String currency = "VND";

    @Column(name = "bank_transaction_ref", nullable = false, length = 120)
    private String bankTransactionRef;

    @Column(name = "evidence_url", columnDefinition = "TEXT")
    private String evidenceUrl;

    @Column(columnDefinition = "TEXT")
    private String note;

    @Column(nullable = false, length = 24)
    private String status = "RECORDED";

    @Column(name = "outflow_transaction_id")
    private UUID outflowTransactionId;

    @Column(name = "inflow_transaction_id")
    private UUID inflowTransactionId;

    @Column(name = "swept_at", nullable = false)
    private Instant sweptAt;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "cancelled_by")
    private UUID cancelledBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason", columnDefinition = "TEXT")
    private String cancelReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.sweptAt == null) {
            this.sweptAt = now;
        }
        if (this.currency == null || this.currency.isBlank()) {
            this.currency = "VND";
        }
        if (this.status == null || this.status.isBlank()) {
            this.status = "RECORDED";
        }
    }
}

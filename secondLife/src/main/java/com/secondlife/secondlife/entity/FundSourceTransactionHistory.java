package com.secondlife.secondlife.entity;

import com.secondlife.secondlife.enums.FundReconciliationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "fund_source_transaction_history")
@Getter
@Setter
@NoArgsConstructor
public class FundSourceTransactionHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "fund_transaction_id", nullable = false)
    private UUID fundTransactionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "old_reconciliation_status", length = 30)
    private FundReconciliationStatus oldReconciliationStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_reconciliation_status", length = 30)
    private FundReconciliationStatus newReconciliationStatus;

    @Column(name = "action", nullable = false, length = 40)
    private String action;

    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "actor_role", length = 30)
    private String actorRole;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}

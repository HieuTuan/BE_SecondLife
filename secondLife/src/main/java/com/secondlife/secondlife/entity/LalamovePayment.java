package com.secondlife.secondlife.entity;

import com.secondlife.secondlife.enums.FundReconciliationStatus;
import com.secondlife.secondlife.enums.LalamovePaymentModel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lalamove_payments")
@Getter
@Setter
@NoArgsConstructor
public class LalamovePayment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "payment_code", nullable = false, unique = true, length = 40)
    private String paymentCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_model", nullable = false, length = 30)
    private LalamovePaymentModel paymentModel;

    @Column(name = "provider_name", nullable = false, length = 50)
    private String providerName = "LALAMOVE";

    @Column(name = "provider_account_label", length = 120)
    private String providerAccountLabel;

    @Column(name = "source_account_id")
    private UUID sourceAccountId;

    @Column(name = "source_account_code_snapshot", length = 40)
    private String sourceAccountCodeSnapshot;

    @Column(name = "source_bank_name_snapshot", length = 120)
    private String sourceBankNameSnapshot;

    @Column(name = "source_account_number_masked", length = 50)
    private String sourceAccountNumberMasked;

    @Column(name = "source_account_holder_snapshot", length = 150)
    private String sourceAccountHolderSnapshot;

    @Column(name = "amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "VND";

    @Column(name = "external_bank_reference", length = 120)
    private String externalBankReference;

    @Column(name = "invoice_number", length = 120)
    private String invoiceNumber;

    @Column(name = "payment_date", nullable = false)
    private Instant paymentDate;

    @Column(name = "evidence_url", columnDefinition = "TEXT")
    private String evidenceUrl;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    @Column(name = "fund_source_transaction_id")
    private UUID fundSourceTransactionId;

    @Column(name = "status", nullable = false, length = 30)
    private String status = "RECORDED";

    @Enumerated(EnumType.STRING)
    @Column(name = "reconciliation_status", nullable = false, length = 30)
    private FundReconciliationStatus reconciliationStatus = FundReconciliationStatus.PENDING_RECONCILIATION;

    @Column(name = "recorded_by")
    private UUID recordedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}

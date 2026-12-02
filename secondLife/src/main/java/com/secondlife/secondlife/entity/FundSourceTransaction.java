package com.secondlife.secondlife.entity;

import com.secondlife.secondlife.enums.FundFlowDirection;
import com.secondlife.secondlife.enums.FundReconciliationStatus;
import com.secondlife.secondlife.enums.FundSourceTransactionType;
import com.secondlife.secondlife.enums.FundTransactionStatus;
import com.secondlife.secondlife.enums.FundTransferStatus;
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
@Table(name = "fund_source_transactions")
@Getter
@Setter
@NoArgsConstructor
public class FundSourceTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "transaction_code", nullable = false, unique = true, length = 40)
    private String transactionCode;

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

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 20)
    private FundFlowDirection direction;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 40)
    private FundSourceTransactionType transactionType;

    @Column(name = "reference_type", nullable = false, length = 40)
    private String referenceType;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Column(name = "reference_code", length = 80)
    private String referenceCode;

    @Column(name = "withdrawal_id")
    private UUID withdrawalId;

    @Column(name = "wallet_transaction_id")
    private UUID walletTransactionId;

    @Column(name = "sepay_transaction_id")
    private Long sepayTransactionId;

    @Column(name = "deposit_request_id")
    private UUID depositRequestId;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(name = "shipment_id")
    private UUID shipmentId;

    @Column(name = "lalamove_payment_id")
    private UUID lalamovePaymentId;

    @Column(name = "amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 10)
    private String currency = "VND";

    @Column(name = "external_bank_reference", length = 120)
    private String externalBankReference;

    @Column(name = "transfer_description", columnDefinition = "TEXT")
    private String transferDescription;

    @Column(name = "destination_bank_code", length = 30)
    private String destinationBankCode;

    @Column(name = "destination_bank_name", length = 120)
    private String destinationBankName;

    @Column(name = "destination_account_number", length = 50)
    private String destinationAccountNumber;

    @Column(name = "destination_account_holder", length = 150)
    private String destinationAccountHolder;

    @Column(name = "related_user_id")
    private UUID relatedUserId;

    @Column(name = "related_user_name", length = 150)
    private String relatedUserName;

    @Column(name = "related_user_role", length = 30)
    private String relatedUserRole;

    @Column(name = "accepted_by_staff_id")
    private UUID acceptedByStaffId;

    @Column(name = "evidence_uploaded_by_staff_id")
    private UUID evidenceUploadedByStaffId;

    @Column(name = "confirmed_by_staff_id")
    private UUID confirmedByStaffId;

    @Column(name = "evidence_url", columnDefinition = "TEXT")
    private String evidenceUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "transfer_status", nullable = false, length = 30)
    private FundTransferStatus transferStatus = FundTransferStatus.RECORDED;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_status", nullable = false, length = 30)
    private FundTransactionStatus transactionStatus = FundTransactionStatus.RECORDED;

    @Enumerated(EnumType.STRING)
    @Column(name = "reconciliation_status", nullable = false, length = 30)
    private FundReconciliationStatus reconciliationStatus = FundReconciliationStatus.PENDING_RECONCILIATION;

    @Column(name = "reconciled_by")
    private UUID reconciledBy;

    @Column(name = "reconciled_at")
    private Instant reconciledAt;

    @Column(name = "reconciliation_note", columnDefinition = "TEXT")
    private String reconciliationNote;

    @Column(name = "occurred_at")
    private Instant occurredAt;

    @Column(name = "transferred_at")
    private Instant transferredAt;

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
        if (this.occurredAt == null) {
            this.occurredAt = this.transferredAt != null ? this.transferredAt : this.createdAt;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}

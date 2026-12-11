package com.secondlife.secondlife.entity;

import com.secondlife.secondlife.enums.InspectionAppealStatus;
import com.secondlife.secondlife.enums.InspectionAppointmentShift;
import com.secondlife.secondlife.enums.InspectionAppointmentStatus;
import com.secondlife.secondlife.enums.InspectionComplexityLevel;
import com.secondlife.secondlife.enums.InspectionFeePayer;
import com.secondlife.secondlife.enums.InspectionOrderType;
import com.secondlife.secondlife.enums.InspectionScope;
import com.secondlife.secondlife.event.ResourceChanged;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "inspection_orders")
@Getter
@Setter
@NoArgsConstructor
public class InspectionOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "post_id", nullable = false)
    private Post post;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inspector_id")
    private User inspector; // Được phân công sau bởi Manager

    @Column(name = "inspector_confirmed", nullable = false)
    private Boolean inspectorConfirmed = false;

    @Column(name = "inspector_confirmed_at")
    private Instant inspectorConfirmedAt;

    @Column(name = "assignment_locked", nullable = false)
    private Boolean assignmentLocked = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inspection_center_id")
    private User inspectionCenter;

    @Column(name = "inspection_shipping_quote_id")
    private UUID inspectionShippingQuoteId;

    @Column(name = "pre_listing_quote_id")
    private UUID preListingQuoteId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "checklist_template_id")
    private InspectionChecklistTemplate checklistTemplate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fee_proposal_id")
    private InspectionFeeProposal feeProposal;

    @Enumerated(EnumType.STRING)
    @Column(name = "complexity_level", length = 2)
    private InspectionComplexityLevel complexityLevel;

    @Column(name = "checklist_snapshot_json", columnDefinition = "TEXT")
    private String checklistSnapshotJson;

    @Column(name = "platform_fee_rate_snapshot", precision = 9, scale = 6)
    private BigDecimal platformFeeRateSnapshot;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "buyer_id")
    private User buyer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "seller_id")
    private User seller;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "negotiation_id")
    private Negotiation negotiation;

    @Enumerated(EnumType.STRING)
    @Column(name = "inspection_scope", nullable = false, length = 30)
    private InspectionScope inspectionScope = InspectionScope.BUYER_REQUEST;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_type", length = 30)
    private InspectionOrderType orderType = InspectionOrderType.AT_CENTER;

    @Enumerated(EnumType.STRING)
    @Column(name = "fee_payer", length = 30)
    private InspectionFeePayer feePayer = InspectionFeePayer.BUYER_PAYS;

    @Column(name = "buyer_fee_percent")
    private Integer buyerFeePercent;

    @Column(name = "previous_buyer_fee_percent")
    private Integer previousBuyerFeePercent;

    @Column(name = "status", nullable = false, length = 30)
    private String status = "PENDING"; // WAITING_FEE_PAYMENT, CONFIRMED_PENDING_DISPATCH, DISPATCHED, SCHEDULED, SHIPPING_TO_CENTER, INSPECTING, PASSED, FAILED, CANCELLED, PAYMENT_EXPIRED

    @Column(name = "note", columnDefinition = "TEXT")
    private String note; // Ghi chú kết quả kiểm định của Inspector

    @Column(name = "inspection_fee", precision = 18, scale = 2, nullable = false)
    private BigDecimal inspectionFee = BigDecimal.ZERO; // Phí kiểm định cơ sở

    @Column(name = "shipping_fee", precision = 18, scale = 2, nullable = false)
    private BigDecimal shippingFee = BigDecimal.ZERO; // Phí vận chuyển chiều đi

    @Column(name = "cash_shipping_simulation", nullable = false)
    private boolean cashShippingSimulation;

    @Column(name = "corporate_shipping", nullable = false)
    private boolean corporateShipping;

    @Column(name = "buyer_fee_share", precision = 18, scale = 2)
    private BigDecimal buyerFeeShare = BigDecimal.ZERO;

    @Column(name = "seller_fee_share", precision = 18, scale = 2)
    private BigDecimal sellerFeeShare = BigDecimal.ZERO;

    @Column(name = "travel_distance_km", precision = 8, scale = 2)
    private BigDecimal travelDistanceKm = BigDecimal.ZERO;

    @Column(name = "travel_fee", precision = 18, scale = 2)
    private BigDecimal travelFee = BigDecimal.ZERO;

    @Column(name = "return_shipping_reserve_fee", precision = 18, scale = 2)
    private BigDecimal returnShippingReserveFee = BigDecimal.ZERO;

    @Column(name = "buyer_commitment_deposit", precision = 18, scale = 2, nullable = false)
    private BigDecimal buyerCommitmentDeposit = BigDecimal.ZERO;

    @Column(name = "approval_deadline")
    private Instant approvalDeadline;

    @Column(name = "payment_deadline")
    private Instant paymentDeadline;

    @Column(name = "buyer_paid_at")
    private Instant buyerPaidAt;

    @Column(name = "seller_paid_at")
    private Instant sellerPaidAt;

    @Column(name = "fee_settled_at")
    private Instant feeSettledAt;

    @Column(name = "appointment_scheduled_at")
    private Instant appointmentScheduledAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "appointment_shift", length = 10)
    private InspectionAppointmentShift appointmentShift;

    @Column(name = "appointment_note", length = 500)
    private String appointmentNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "appointment_status", length = 30)
    private InspectionAppointmentStatus appointmentStatus;

    @Column(name = "counter_scheduled_at")
    private Instant counterScheduledAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "counter_shift", length = 10)
    private InspectionAppointmentShift counterShift;

    @Column(name = "counter_note", length = 500)
    private String counterNote;

    @Column(name = "appointment_rejection_reason", length = 500)
    private String appointmentRejectionReason;

    @Column(name = "home_check_in_code")
    private UUID homeCheckInCode;

    @Column(name = "home_checked_in_at")
    private Instant homeCheckedInAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_photo_urls", columnDefinition = "jsonb")
    private List<String> evidencePhotoUrls;

    @Column(name = "buyer_delivery_address_json", columnDefinition = "TEXT")
    private String buyerDeliveryAddressJson;

    @Column(name = "checklist_result_json", columnDefinition = "TEXT")
    private String checklistResultJson;

    @Column(name = "video_proof_url", columnDefinition = "TEXT")
    private String videoProofUrl;

    @Column(name = "video_proof_public_id", length = 255)
    private String videoProofPublicId;

    @Column(name = "unboxing_video_url", columnDefinition = "TEXT")
    private String unboxingVideoUrl;

    @Column(name = "unboxing_video_public_id", length = 255)
    private String unboxingVideoPublicId;

    @Column(name = "video_cleanup_status", length = 30)
    private String videoCleanupStatus = "ACTIVE"; // ACTIVE, CLEANED, EXEMPTED

    @Column(name = "video_cleaned_at")
    private Instant videoCleanedAt;

    @Column(name = "video_retention_until")
    private Instant videoRetentionUntil;

    @Column(name = "buyer_consent_zin", nullable = false)
    private boolean buyerConsentZin = false;

    @Column(name = "seller_consent_zin", nullable = false)
    private boolean sellerConsentZin = false;

    @Column(name = "final_payment_deadline")
    private Instant finalPaymentDeadline;

    @Column(name = "final_payment_paid_at")
    private Instant finalPaymentPaidAt;

    @Column(name = "final_item_price", precision = 18, scale = 2)
    private BigDecimal finalItemPrice;

    @Column(name = "final_shipping_fee", precision = 18, scale = 2)
    private BigDecimal finalShippingFee;

    @Column(name = "condition_score")
    private Integer conditionScore;

    @Column(name = "condition_grade", length = 50)
    private String conditionGrade;

    @Column(name = "tamper_seal_id", length = 100)
    private String tamperSealId;

    @Column(name = "barcode", length = 100, unique = true)
    private String barcode;

    @Column(name = "appeal_deadline")
    private Instant appealDeadline;

    @Enumerated(EnumType.STRING)
    @Column(name = "appeal_status", length = 30)
    private InspectionAppealStatus appealStatus = InspectionAppealStatus.NONE;

    @Column(name = "appeal_reason", columnDefinition = "TEXT")
    private String appealReason;

    @Column(name = "appeal_evidence_json", columnDefinition = "TEXT")
    private String appealEvidenceJson;

    @Column(name = "appeal_resolved_at")
    private Instant appealResolvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appeal_resolved_by")
    private User appealResolvedBy;

    @Column(name = "reputation_penalty_applied")
    private boolean reputationPenaltyApplied = false;

    @Column(name = "reputation_penalty_points", precision = 6, scale = 2)
    private BigDecimal reputationPenaltyPoints = BigDecimal.ZERO;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    public int resolveBuyerFeePercent() {
        if (buyerFeePercent != null) return buyerFeePercent;
        return (feePayer == null ? InspectionFeePayer.BUYER_PAYS : feePayer).buyerPercent();
    }

    public BigDecimal buyerShareOf(BigDecimal amount) {
        return InspectionFeePayer.buyerShare(amount, resolveBuyerFeePercent());
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    @jakarta.persistence.Transient
    private final java.util.Set<UUID> removedInspectors = new java.util.HashSet<>();

    public void setInspector(User next) {
        if (inspector != null && inspector.getId() != null
                && (next == null || !inspector.getId().equals(next.getId()))) {
            removedInspectors.add(inspector.getId());
        }
        inspector = next;
    }

    @org.springframework.data.domain.DomainEvents
    List<ResourceChanged> realtimeChanges() {
        var current = ResourceChanged.owned("INSPECTION", id, buyer, seller, inspector, inspectionCenter);
        var removed = removedInspectors.stream().filter(owner -> !current.owners().contains(owner)).toList();
        return removed.isEmpty() ? List.of(current)
                : List.of(current, new ResourceChanged("INSPECTION", null, removed));
    }

    @org.springframework.data.domain.AfterDomainEventPublication
    void clearRemovedInspectors() {
        removedInspectors.clear();
    }
}

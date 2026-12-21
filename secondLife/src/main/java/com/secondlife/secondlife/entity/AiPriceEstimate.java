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
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Immutable
@Table(name = "ai_price_estimates")
@Getter
@Setter
@NoArgsConstructor
public class AiPriceEstimate {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "estimate_id")
    private UUID id;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(name = "request_id", updatable = false)
    private UUID requestId;

    @Column(name = "input_fingerprint", length = 64, updatable = false)
    private String inputFingerprint;

    @Column(name = "input_snapshot", columnDefinition = "TEXT", updatable = false)
    private String inputSnapshot;

    @Column(name = "model_version", length = 100)
    private String modelVersion;

    @Column(name = "fair_price_min", precision = 18, scale = 2)
    private BigDecimal fairPriceMin;

    @Column(name = "fair_price_max", precision = 18, scale = 2)
    private BigDecimal fairPriceMax;

    @Column(name = "suggested_price", precision = 18, scale = 2)
    private BigDecimal suggestedPrice;

    @Column(name = "expected_sell_time", length = 100)
    private String expectedSellTime;

    @Column(name = "confidence_level", length = 30)
    private String confidenceLevel;

    @Column(name = "confidence_score")
    private Integer confidenceScore;

    @Column(name = "pricing_regime", length = 40)
    private String pricingRegime;

    @Column(name = "abstained", nullable = false)
    private boolean abstained = false;

    @Column(name = "guardrail_applied", nullable = false)
    private boolean guardrailApplied = false;

    @Column(name = "guardrail_note", columnDefinition = "TEXT")
    private String guardrailNote;

    @Column(name = "evidence_summary", columnDefinition = "TEXT")
    private String evidenceSummary;

    @Column(name = "evidence_json", columnDefinition = "TEXT")
    private String evidenceJson;

    @Column(name = "comparable_count", nullable = false)
    private int comparableCount = 0;

    @Column(name = "benchmark_count", nullable = false)
    private int benchmarkCount = 0;

    @Column(name = "web_source_count", nullable = false)
    private int webSourceCount = 0;

    @Column(name = "created_at")
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}

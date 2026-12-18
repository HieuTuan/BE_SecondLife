package com.secondlife.secondlife.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "ai_valuation_policies")
@Getter
@Setter
@NoArgsConstructor
public class AiValuationPolicy {

    public static final String DEFAULT_POLICY_KEY = "DEFAULT";

    @Id
    private UUID id;

    @Column(name = "policy_key", nullable = false, unique = true, length = 40)
    private String policyKey = DEFAULT_POLICY_KEY;

    @Column(name = "min_comparable_samples", nullable = false)
    private int minComparableSamples = 3;

    @Column(name = "comparable_lookback_days", nullable = false)
    private int comparableLookbackDays = 180;

    @Column(name = "google_search_grounding_enabled", nullable = false)
    private boolean googleSearchGroundingEnabled = true;

    @Column(name = "google_search_cache_ttl_hours", nullable = false)
    private int googleSearchCacheTtlHours = 72;

    @Column(name = "google_search_daily_limit", nullable = false)
    private int googleSearchDailyLimit = 50;

    @Column(name = "google_search_timeout_ms", nullable = false)
    private int googleSearchTimeoutMs = 8000;

    @Column(name = "abstain_when_insufficient_evidence", nullable = false)
    private boolean abstainWhenInsufficientEvidence = true;

    @Column(name = "max_guardrail_deviation_percent", nullable = false)
    private int maxGuardrailDeviationPercent = 35;

    @Column(name = "default_annual_depreciation_rate", nullable = false, precision = 5, scale = 4)
    private BigDecimal defaultAnnualDepreciationRate = new BigDecimal("0.1500");

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.policyKey == null || this.policyKey.isBlank()) {
            this.policyKey = DEFAULT_POLICY_KEY;
        }
        this.updatedAt = Instant.now();
    }
}

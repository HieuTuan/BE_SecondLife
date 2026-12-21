package com.secondlife.secondlife.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "valuation_web_grounding_cache")
@Getter
@Setter
@NoArgsConstructor
public class ValuationWebGroundingCache {

    @Id
    private UUID id;

    @Column(name = "cache_key", nullable = false, unique = true, length = 255)
    private String cacheKey;

    @Column(name = "item_id")
    private UUID itemId;

    @Column(name = "query_text", nullable = false, columnDefinition = "TEXT")
    private String queryText;

    @Column(name = "estimated_min", precision = 18, scale = 2)
    private BigDecimal estimatedMin;

    @Column(name = "estimated_max", precision = 18, scale = 2)
    private BigDecimal estimatedMax;

    @Column(name = "sources_json", columnDefinition = "TEXT")
    private String sourcesJson;

    @Column(name = "hit_count", nullable = false)
    private int hitCount = 0;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @PrePersist
    protected void onCreate() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.fetchedAt == null) {
            this.fetchedAt = Instant.now();
        }
    }
}

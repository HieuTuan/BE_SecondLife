package com.secondlife.secondlife.entity;

import com.secondlife.secondlife.enums.ValuationPricingRegime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "valuation_market_references")
@Getter
@Setter
@NoArgsConstructor
public class ValuationMarketReference {

    @Id
    private UUID id;

    @Column(name = "category_id")
    private UUID categoryId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", insertable = false, updatable = false)
    private Category category;

    @Column(name = "item_id")
    private UUID itemId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id", insertable = false, updatable = false)
    private Item item;

    @Column(name = "brand", length = 120)
    private String brand;

    @Column(name = "model_keyword", nullable = false, length = 200)
    private String modelKeyword;

    @Column(name = "search_keywords", columnDefinition = "TEXT")
    private String searchKeywords;

    @Column(name = "new_retail_price", precision = 18, scale = 2)
    private BigDecimal newRetailPrice;

    @Column(name = "used_price_min", nullable = false, precision = 18, scale = 2)
    private BigDecimal usedPriceMin;

    @Column(name = "used_price_max", nullable = false, precision = 18, scale = 2)
    private BigDecimal usedPriceMax;

    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_regime", nullable = false, length = 40)
    private ValuationPricingRegime pricingRegime = ValuationPricingRegime.STANDARD_DEPRECIATION;

    @Column(name = "source_name", nullable = false, length = 160)
    private String sourceName;

    @Column(name = "source_url", columnDefinition = "TEXT")
    private String sourceUrl;

    @Column(name = "reference_date", nullable = false)
    private LocalDate referenceDate = LocalDate.now();

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
        if (this.referenceDate == null) {
            this.referenceDate = LocalDate.now();
        }
        if (this.pricingRegime == null) {
            this.pricingRegime = ValuationPricingRegime.STANDARD_DEPRECIATION;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}

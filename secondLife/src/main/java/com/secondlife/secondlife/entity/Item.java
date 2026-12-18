package com.secondlife.secondlife.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.secondlife.secondlife.enums.ValuationPricingRegime;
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
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "items")
@Getter
@Setter
@NoArgsConstructor
public class Item {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(name = "name", nullable = false)
    private String name;

    @JsonIgnore
    @Column(name = "seed_key", length = 100, unique = true)
    private String seedKey;

    @Column(name = "is_selectable", nullable = false)
    private boolean selectable = true;

    @Column(name = "replacement_for_item_id")
    private UUID replacementForItemId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replacement_for_item_id", insertable = false, updatable = false)
    private Item replacementForItem;

    @Column(name = "variant_code", length = 60)
    private String variantCode;

    @Column(name = "inspection_supported", nullable = false)
    private boolean inspectionSupported = true;

    @Column(name = "mandatory_high_value_inspection", nullable = false)
    private boolean mandatoryHighValueInspection = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_regime", nullable = false, length = 40)
    private ValuationPricingRegime pricingRegime = ValuationPricingRegime.STANDARD_DEPRECIATION;

    @Column(name = "annual_depreciation_rate", precision = 5, scale = 4)
    private BigDecimal annualDepreciationRate;
}

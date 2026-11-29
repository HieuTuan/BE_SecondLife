package com.secondlife.secondlife.entity;

import com.secondlife.secondlife.enums.InspectionOrderType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pre_listing_inspection_quotes")
@Getter
@Setter
public class PreListingInspectionQuote {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(nullable = false)
    private UUID postId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InspectionOrderType orderType;
    @Column(nullable = false)
    private Instant expiresAt;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String quoteJson;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String sellerPickupJson;
}

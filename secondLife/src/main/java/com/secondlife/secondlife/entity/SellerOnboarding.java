package com.secondlife.secondlife.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "seller_onboarding")
@Getter
@Setter
@NoArgsConstructor
public class SellerOnboarding {
    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    private User user;
    @Column(nullable = false, length = 30)
    private String shopName;
    @Column(nullable = false, length = 255)
    private String email;
    @Column(nullable = false, length = 16)
    private String phone;
    @Column(columnDefinition = "TEXT")
    private String pickupAddressJson;
    private Integer pickupProvinceId;
    private Integer pickupWardId;
    private Instant emailVerifiedAt;
    @JsonIgnore
    @Column(length = 255)
    private String emailOtpHash;
    private Instant emailOtpExpiresAt;
    private Instant emailOtpSentAt;
    @Column(nullable = false)
    private int emailOtpAttempts;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    void created() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void updated() {
        updatedAt = Instant.now();
    }
}

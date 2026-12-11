package com.secondlife.secondlife.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "withdrawal_mobile_upload_sessions")
@Getter
@Setter
@NoArgsConstructor
public class WithdrawalMobileUploadSession {
    @Id
    @Column(length = 36)
    private String id;
    @Column(length = 64, unique = true)
    private String tokenHash;
    @Column(nullable = false)
    private UUID withdrawalId;
    @Column(nullable = false)
    private UUID actorId;
    @Column(nullable = false, length = 40)
    private String requestCode;
    @Column(nullable = false, length = 24)
    private String purpose;
    @Column(nullable = false)
    private int maxFiles;
    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;
    @Column(length = 120)
    private String bankName;
    @Column(nullable = false, length = 8)
    private String maskedAccountNumber;
    @Column(length = 150)
    private String accountHolderName;
    @Column(nullable = false, length = 12)
    private String status = "PENDING";
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    @Column(nullable = false, updatable = false)
    private Instant expiresAt;
    @Column(nullable = false)
    private Instant retainUntil;
    private Instant uploadedAt;
    @Column(columnDefinition = "text")
    private String evidenceUrl;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> evidenceUrls = new ArrayList<>();
}

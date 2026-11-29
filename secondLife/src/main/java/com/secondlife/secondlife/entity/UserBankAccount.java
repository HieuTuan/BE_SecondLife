package com.secondlife.secondlife.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_bank_accounts")
@Getter
@Setter
@NoArgsConstructor
public class UserBankAccount {
    @Id
    @GeneratedValue
    private UUID id;
    @Column(nullable = false)
    private UUID userId;
    @Column(nullable = false, length = 20)
    private String bankCode;
    @Column(nullable = false, length = 120)
    private String bankName;
    @Column(nullable = false, length = 30)
    private String accountNumber;
    @Column(nullable = false, length = 150)
    private String accountHolderName;
    @Column(name = "is_primary", nullable = false)
    private boolean primary;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;
}

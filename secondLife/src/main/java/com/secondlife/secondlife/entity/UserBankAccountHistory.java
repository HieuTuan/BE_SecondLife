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
@Table(name = "user_bank_account_history")
@Getter
@Setter
@NoArgsConstructor
public class UserBankAccountHistory {
    @Id
    @GeneratedValue
    private UUID id;
    @Column(nullable = false)
    private UUID userId;
    private UUID bankAccountId;
    @Column(nullable = false, length = 30)
    private String action;
    @Column(length = 20)
    private String previousBankCode;
    @Column(length = 120)
    private String previousBankName;
    @Column(length = 30)
    private String previousAccountNumber;
    @Column(length = 150)
    private String previousAccountHolderName;
    @Column(length = 20)
    private String bankCode;
    @Column(length = 120)
    private String bankName;
    @Column(length = 30)
    private String accountNumber;
    @Column(length = 150)
    private String accountHolderName;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}

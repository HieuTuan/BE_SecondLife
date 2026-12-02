package com.secondlife.secondlife.entity;

import com.secondlife.secondlife.enums.PolicyAcceptanceContext;
import com.secondlife.secondlife.enums.PolicyAcceptanceSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "user_policy_acceptances",
        uniqueConstraints = @UniqueConstraint(name = "uq_user_policy_acceptance", columnNames = {"user_id", "policy_version_id"})
)
@Getter
@Setter
@NoArgsConstructor
public class UserPolicyAcceptance {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "policy_version_id", nullable = false, updatable = false)
    private PolicyVersion policyVersion;

    @Column(name = "first_accepted_at", nullable = false, updatable = false)
    private Instant firstAcceptedAt;

    @Column(name = "last_confirmed_at", nullable = false)
    private Instant lastConfirmedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 30)
    private PolicyAcceptanceSource source;

    @Enumerated(EnumType.STRING)
    @Column(name = "context", nullable = false, length = 30)
    private PolicyAcceptanceContext context;

    @Column(name = "accepted_roles", length = 255)
    private String acceptedRoles;

    @Column(name = "locale", nullable = false, length = 10)
    private String locale = "vi";

    @Column(name = "content_hash", length = 64)
    private String contentHash;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.firstAcceptedAt == null) {
            this.firstAcceptedAt = now;
        }
        if (this.lastConfirmedAt == null) {
            this.lastConfirmedAt = this.firstAcceptedAt;
        }
        if (this.locale == null || this.locale.isBlank()) {
            this.locale = "vi";
        }
    }
}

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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_policy_acceptance_events")
@Getter
@Setter
@NoArgsConstructor
public class UserPolicyAcceptanceEvent {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "policy_version_id", nullable = false, updatable = false)
    private PolicyVersion policyVersion;

    @Column(name = "accepted_at", nullable = false, updatable = false)
    private Instant acceptedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 30, updatable = false)
    private PolicyAcceptanceSource source;

    @Enumerated(EnumType.STRING)
    @Column(name = "context", nullable = false, length = 30, updatable = false)
    private PolicyAcceptanceContext context;

    @Column(name = "accepted_roles", length = 255, updatable = false)
    private String acceptedRoles;

    @Column(name = "locale", nullable = false, length = 10, updatable = false)
    private String locale = "vi";

    @Column(name = "content_hash", length = 64, updatable = false)
    private String contentHash;

    @PrePersist
    void onCreate() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.acceptedAt == null) {
            this.acceptedAt = Instant.now();
        }
        if (this.locale == null || this.locale.isBlank()) {
            this.locale = "vi";
        }
    }
}

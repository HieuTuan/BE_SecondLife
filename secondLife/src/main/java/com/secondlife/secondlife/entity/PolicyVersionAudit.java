package com.secondlife.secondlife.entity;

import com.secondlife.secondlife.enums.PolicyAuditAction;
import com.secondlife.secondlife.enums.PolicyType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

@Entity
@Immutable
@Table(name = "policy_version_audits")
@Getter
@Setter
@NoArgsConstructor
public class PolicyVersionAudit {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "policy_version_id", nullable = false, updatable = false)
    private UUID policyVersionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "policy_type", nullable = false, length = 50, updatable = false)
    private PolicyType policyType;

    @Column(name = "version", nullable = false, length = 50, updatable = false)
    private String version;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 40, updatable = false)
    private PolicyAuditAction action;

    @Column(name = "actor_id", updatable = false)
    private UUID actorId;

    @Column(name = "old_metadata", columnDefinition = "TEXT", updatable = false)
    private String oldMetadata;

    @Column(name = "new_metadata", columnDefinition = "TEXT", updatable = false)
    private String newMetadata;

    @Column(name = "reason", columnDefinition = "TEXT", updatable = false)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}

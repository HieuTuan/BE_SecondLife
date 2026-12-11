package com.secondlife.secondlife.entity;

import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyType;
import com.secondlife.secondlife.enums.PolicyVersionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "policy_versions",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_policy_versions_scope_version",
                columnNames = {"policy_type", "audience", "language", "version"}
        )
)
@Getter
@Setter
@NoArgsConstructor
public class PolicyVersion {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "policy_type", nullable = false, length = 50, updatable = false)
    private PolicyType policyType;

    @Enumerated(EnumType.STRING)
    @Column(name = "audience", nullable = false, length = 30)
    private PolicyAudience audience = PolicyAudience.ALL_USERS;

    @Column(name = "language", nullable = false, length = 10)
    private String language = "vi";

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "version", nullable = false, length = 50)
    private String version;

    @Column(name = "content_markdown", nullable = false, columnDefinition = "TEXT")
    private String contentMarkdown;

    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PolicyVersionStatus status;

    @Column(name = "requires_reacceptance", nullable = false)
    private boolean requiresReacceptance = true;

    @Column(name = "mandatory_acceptance", nullable = false)
    private boolean mandatoryAcceptance = true;

    @Column(name = "change_summary", columnDefinition = "TEXT")
    private String changeSummary;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "effective_at")
    private Instant effectiveAt;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "published_by")
    private UUID publishedBy;

    @Column(name = "archived_by")
    private UUID archivedBy;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @Column(name = "scheduled_by")
    private UUID scheduledBy;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Version
    @Column(name = "lock_version", nullable = false)
    private Long lockVersion = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.audience == null) {
            this.audience = PolicyAudience.ALL_USERS;
        }
        if (this.language == null || this.language.isBlank()) {
            this.language = "vi";
        }
        if (this.lockVersion == null) {
            this.lockVersion = 0L;
        }
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}

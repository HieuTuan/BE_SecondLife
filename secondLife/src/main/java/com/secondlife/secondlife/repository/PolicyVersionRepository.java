package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.PolicyVersion;
import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyType;
import com.secondlife.secondlife.enums.PolicyVersionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PolicyVersionRepository extends JpaRepository<PolicyVersion, UUID>, JpaSpecificationExecutor<PolicyVersion> {

    Optional<PolicyVersion> findByPolicyTypeAndStatus(PolicyType policyType, PolicyVersionStatus status);

    Optional<PolicyVersion> findByIdAndStatusIn(UUID id, Collection<PolicyVersionStatus> statuses);

    List<PolicyVersion> findByPolicyTypeAndStatusInOrderByPublishedAtDesc(PolicyType policyType, Collection<PolicyVersionStatus> statuses);

    boolean existsByPolicyType(PolicyType policyType);

    boolean existsByPolicyTypeAndVersion(PolicyType policyType, String version);

    Optional<PolicyVersion> findByPolicyTypeAndAudienceAndLanguageAndStatus(
            PolicyType policyType,
            PolicyAudience audience,
            String language,
            PolicyVersionStatus status
    );

    List<PolicyVersion> findByPolicyTypeAndAudienceAndLanguageAndStatusInOrderByPublishedAtDesc(
            PolicyType policyType,
            PolicyAudience audience,
            String language,
            Collection<PolicyVersionStatus> statuses
    );

    List<PolicyVersion> findByPolicyTypeAndAudienceAndLanguageOrderByCreatedAtDesc(
            PolicyType policyType,
            PolicyAudience audience,
            String language
    );

    boolean existsByPolicyTypeAndAudienceAndLanguageAndVersion(
            PolicyType policyType,
            PolicyAudience audience,
            String language,
            String version
    );

    boolean existsByPolicyTypeAndAudienceAndLanguageAndVersionAndIdNot(
            PolicyType policyType,
            PolicyAudience audience,
            String language,
            String version,
            UUID id
    );

    List<PolicyVersion> findByStatus(PolicyVersionStatus status);

    List<PolicyVersion> findAllByOrderByUpdatedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PolicyVersion p where p.status = 'SCHEDULED' and p.effectiveAt is not null and p.effectiveAt <= :now order by p.effectiveAt asc")
    List<PolicyVersion> findDueScheduledVersionsForUpdate(@Param("now") Instant now);
}

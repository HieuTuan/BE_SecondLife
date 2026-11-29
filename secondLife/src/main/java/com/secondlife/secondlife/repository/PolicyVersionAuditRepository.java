package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.PolicyVersionAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PolicyVersionAuditRepository extends JpaRepository<PolicyVersionAudit, UUID> {

    Page<PolicyVersionAudit> findByPolicyVersionIdOrderByCreatedAtDesc(UUID policyVersionId, Pageable pageable);

    Page<PolicyVersionAudit> findAllByOrderByCreatedAtDesc(Pageable pageable);
}

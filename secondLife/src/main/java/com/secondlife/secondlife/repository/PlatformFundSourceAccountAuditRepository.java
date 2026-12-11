package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.PlatformFundSourceAccountAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PlatformFundSourceAccountAuditRepository extends JpaRepository<PlatformFundSourceAccountAudit, UUID> {

    List<PlatformFundSourceAccountAudit> findBySourceAccountIdOrderByCreatedAtDesc(UUID sourceAccountId);
}

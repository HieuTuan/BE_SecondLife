package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.AiValuationPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AiValuationPolicyRepository extends JpaRepository<AiValuationPolicy, UUID> {
    Optional<AiValuationPolicy> findByPolicyKey(String policyKey);
}

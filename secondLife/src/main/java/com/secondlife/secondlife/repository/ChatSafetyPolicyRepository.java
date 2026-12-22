package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.ChatSafetyPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ChatSafetyPolicyRepository extends JpaRepository<ChatSafetyPolicy, UUID> {
    Optional<ChatSafetyPolicy> findByPolicyKey(String policyKey);
}

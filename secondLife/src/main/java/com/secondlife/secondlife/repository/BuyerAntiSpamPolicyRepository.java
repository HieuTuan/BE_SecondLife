package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.BuyerAntiSpamPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface BuyerAntiSpamPolicyRepository extends JpaRepository<BuyerAntiSpamPolicy, UUID> {

    Optional<BuyerAntiSpamPolicy> findByPolicyKey(String policyKey);
}

package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.ValuationMarketReference;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.UUID;

public interface ValuationMarketReferenceRepository
        extends JpaRepository<ValuationMarketReference, UUID>, JpaSpecificationExecutor<ValuationMarketReference> {

    List<ValuationMarketReference> findByActiveTrueOrderByUpdatedAtDesc();
}

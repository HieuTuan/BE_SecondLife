package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.ValuationWebGroundingCache;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ValuationWebGroundingCacheRepository extends JpaRepository<ValuationWebGroundingCache, UUID> {
    Optional<ValuationWebGroundingCache> findByCacheKey(String cacheKey);

    long countByFetchedAtAfter(Instant since);
}

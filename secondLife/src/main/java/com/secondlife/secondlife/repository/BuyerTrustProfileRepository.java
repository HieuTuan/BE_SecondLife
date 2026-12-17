package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.BuyerTrustProfile;
import com.secondlife.secondlife.enums.BuyerRiskLevel;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BuyerTrustProfileRepository extends JpaRepository<BuyerTrustProfile, UUID> {

    Optional<BuyerTrustProfile> findByUserId(UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM BuyerTrustProfile p WHERE p.user.id = :userId")
    Optional<BuyerTrustProfile> findByUserIdForUpdate(@Param("userId") UUID userId);

    @EntityGraph(attributePaths = {"user", "user.profile"})
    @Query("""
            SELECT p FROM BuyerTrustProfile p
            JOIN p.user u
            LEFT JOIN u.profile up
            WHERE (:riskLevel IS NULL OR p.riskLevel = :riskLevel)
              AND (:flaggedOnly = FALSE OR p.fraudFlagged = TRUE)
              AND (:cooldownOnly = FALSE OR (p.cooldownUntil IS NOT NULL AND p.cooldownUntil > :now))
              AND (:q IS NULL OR :q = ''
                   OR LOWER(u.email) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(up.fullName, '')) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY p.fraudFlagged DESC, p.trustScore ASC, p.updatedAt DESC
            """)
    Page<BuyerTrustProfile> searchProfiles(
            @Param("riskLevel") BuyerRiskLevel riskLevel,
            @Param("flaggedOnly") boolean flaggedOnly,
            @Param("cooldownOnly") boolean cooldownOnly,
            @Param("now") Instant now,
            @Param("q") String q,
            Pageable pageable);
}

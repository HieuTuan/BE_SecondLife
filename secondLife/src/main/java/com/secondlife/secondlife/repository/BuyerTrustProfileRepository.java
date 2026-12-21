package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.BuyerTrustProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface BuyerTrustProfileRepository
        extends JpaRepository<BuyerTrustProfile, UUID>, JpaSpecificationExecutor<BuyerTrustProfile> {

    Optional<BuyerTrustProfile> findByUserId(UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM BuyerTrustProfile p WHERE p.user.id = :userId")
    Optional<BuyerTrustProfile> findByUserIdForUpdate(@Param("userId") UUID userId);

    @Override
    @EntityGraph(attributePaths = {"user", "user.profile"})
    Page<BuyerTrustProfile> findAll(Specification<BuyerTrustProfile> spec, Pageable pageable);
}

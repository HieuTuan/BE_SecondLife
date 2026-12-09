package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.PlatformProfitSweep;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public interface PlatformProfitSweepRepository extends JpaRepository<PlatformProfitSweep, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM PlatformProfitSweep s WHERE s.id = :id")
    Optional<PlatformProfitSweep> findByIdForUpdate(@Param("id") UUID id);

    @Query("SELECT COALESCE(SUM(s.amount), 0) FROM PlatformProfitSweep s WHERE s.status <> 'CANCELLED'")
    BigDecimal sumActiveSweptAmount();

    long countByStatusNot(String excludedStatus);

    Page<PlatformProfitSweep> findAllByOrderBySweptAtDescCreatedAtDesc(Pageable pageable);
}

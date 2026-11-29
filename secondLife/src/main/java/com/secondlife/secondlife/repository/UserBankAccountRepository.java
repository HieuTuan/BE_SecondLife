package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.UserBankAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface UserBankAccountRepository extends JpaRepository<UserBankAccount, UUID> {
    List<UserBankAccount> findByUserIdOrderByPrimaryDescUpdatedAtDescIdDesc(UUID userId);

    boolean existsByUserId(UUID userId);

    @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(hashtextextended(cast(:userId as text), 144011))",
            nativeQuery = true)
    void lockChangesForUser(@Param("userId") UUID userId);
}

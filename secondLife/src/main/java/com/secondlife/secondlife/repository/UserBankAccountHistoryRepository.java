package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.UserBankAccountHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UserBankAccountHistoryRepository extends JpaRepository<UserBankAccountHistory, UUID> {
    List<UserBankAccountHistory> findTop50ByUserIdOrderByCreatedAtDesc(UUID userId);
}

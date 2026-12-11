package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.FundSourceTransactionHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FundSourceTransactionHistoryRepository extends JpaRepository<FundSourceTransactionHistory, UUID> {

    List<FundSourceTransactionHistory> findByFundTransactionIdOrderByCreatedAtAsc(UUID fundTransactionId);
}

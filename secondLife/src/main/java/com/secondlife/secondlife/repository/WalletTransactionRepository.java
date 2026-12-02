package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.WalletTransaction;
import com.secondlife.secondlife.enums.WalletTransactionReferenceType;
import com.secondlife.secondlife.enums.WalletTransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, UUID>,
        JpaSpecificationExecutor<WalletTransaction> {
    Page<WalletTransaction> findByWalletId(UUID walletId, Pageable pageable);
    Optional<WalletTransaction> findByIdAndWalletUserId(UUID id, UUID userId);
    Optional<WalletTransaction> findFirstByReferenceTypeAndReferenceIdAndTypeOrderByCreatedAtAsc(
            WalletTransactionReferenceType referenceType,
            UUID referenceId,
            WalletTransactionType type);
    List<WalletTransaction> findByReferenceTypeAndReferenceIdOrderByCreatedAtAsc(
            WalletTransactionReferenceType referenceType,
            UUID referenceId);
}

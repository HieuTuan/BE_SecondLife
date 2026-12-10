package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.PlatformFundSourceAccount;
import com.secondlife.secondlife.enums.FundSourceAccountStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlatformFundSourceAccountRepository extends JpaRepository<PlatformFundSourceAccount, UUID> {

    List<PlatformFundSourceAccount> findAllByOrderByStatusAscCreatedAtDesc();

    List<PlatformFundSourceAccount> findByStatusAndAllowStaffWithdrawalTrueOrderByInternalCodeAsc(FundSourceAccountStatus status);

    Optional<PlatformFundSourceAccount> findFirstByAccountNumberAndStatusOrderByCreatedAtAsc(
            String accountNumber,
            FundSourceAccountStatus status);

    Optional<PlatformFundSourceAccount> findFirstByAccountNumberOrderByCreatedAtAsc(
            String accountNumber);

    Optional<PlatformFundSourceAccount> findByInternalCodeIgnoreCaseAndStatus(
            String internalCode,
            FundSourceAccountStatus status);

    List<PlatformFundSourceAccount> findByStatusOrderByCreatedAtAsc(FundSourceAccountStatus status);

    boolean existsByInternalCodeIgnoreCase(String internalCode);

    boolean existsByInternalCodeIgnoreCaseAndIdNot(String internalCode, UUID id);

    long countByStatusAndAllowStaffWithdrawalTrue(FundSourceAccountStatus status);
}

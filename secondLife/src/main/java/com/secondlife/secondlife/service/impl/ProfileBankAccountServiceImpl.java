package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.BankAccountRequest;
import com.secondlife.secondlife.dto.response.BankAccountHistoryResponse;
import com.secondlife.secondlife.dto.response.BankAccountResponse;
import com.secondlife.secondlife.entity.UserBankAccount;
import com.secondlife.secondlife.entity.UserBankAccountHistory;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.mapper.BankAccountMapper;
import com.secondlife.secondlife.repository.UserBankAccountHistoryRepository;
import com.secondlife.secondlife.repository.UserBankAccountRepository;
import com.secondlife.secondlife.service.ProfileBankAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProfileBankAccountServiceImpl implements ProfileBankAccountService {
    private final UserBankAccountRepository accounts;
    private final UserBankAccountHistoryRepository history;
    private final BankAccountMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public List<BankAccountResponse> list(UUID userId) {
        return accounts.findByUserIdOrderByPrimaryDescUpdatedAtDescIdDesc(userId).stream()
                .map(mapper::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BankAccountHistoryResponse> history(UUID userId) {
        return history.findTop50ByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(mapper::toHistoryResponse).toList();
    }

    @Override
    @Transactional
    public UUID save(UUID userId, BankAccountRequest request) {
        BankAccountRequest details = normalize(request);
        accounts.lockChangesForUser(userId);
        List<UserBankAccount> saved = accounts.findByUserIdOrderByPrimaryDescUpdatedAtDescIdDesc(userId);
        UserBankAccount previous = saved.isEmpty() ? null : saved.getFirst();
        BankAccountRequest previousDetails = previous != null ? detailsOf(previous) : null;
        UserBankAccount account = findMatching(saved, details).orElseGet(() -> newAccount(userId));
        Instant now = Instant.now();
        setPrimary(saved, account, details, now);
        UUID id = accounts.save(account).getId();

        if (previousDetails == null || !sameAccount(previousDetails, details)) {
            recordHistory(userId, id, previousDetails == null ? "CREATED" : "REPLACED", previousDetails, details, now);
        }
        return id;
    }

    @Override
    @Transactional
    public void edit(UUID userId, UUID id, BankAccountRequest request) {
        BankAccountRequest details = normalize(request);
        accounts.lockChangesForUser(userId);
        List<UserBankAccount> saved = accounts.findByUserIdOrderByPrimaryDescUpdatedAtDescIdDesc(userId);
        UserBankAccount account = requireAccount(saved, id);
        if (findMatching(saved, details).filter(other -> !other.getId().equals(id)).isPresent()) {
            throw new ConflictException("Tài khoản ngân hàng này đã được lưu.");
        }
        BankAccountRequest previous = detailsOf(account);
        Instant now = Instant.now();
        setPrimary(saved, account, details, now);
        recordHistory(userId, id, "UPDATED", previous, details, now);
    }

    @Override
    @Transactional
    public void delete(UUID userId, UUID id) {
        accounts.lockChangesForUser(userId);
        List<UserBankAccount> saved = accounts.findByUserIdOrderByPrimaryDescUpdatedAtDescIdDesc(userId);
        UserBankAccount account = requireAccount(saved, id);
        accounts.delete(account);
        if (account.isPrimary()) {
            saved.stream().filter(other -> !other.getId().equals(id))
                    .max(Comparator.comparing(UserBankAccount::getUpdatedAt)
                            .thenComparing(other -> other.getId().toString()))
                    .ifPresent(other -> other.setPrimary(true));
        }
        recordHistory(userId, id, "DELETED", detailsOf(account), null, Instant.now());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void initializeFromWithdrawal(UUID userId, BankAccountRequest request) {
        accounts.lockChangesForUser(userId);
        if (accounts.existsByUserId(userId)) {
            return;
        }
        BankAccountRequest details = normalize(request);
        Instant now = Instant.now();
        UserBankAccount account = newAccount(userId);
        setPrimary(List.of(), account, details, now);
        UUID id = accounts.save(account).getId();
        recordHistory(userId, id, "MIGRATION_BACKFILL", null, details, now);
    }

    private static BankAccountRequest normalize(BankAccountRequest details) {
        return new BankAccountRequest(details.bankCode().trim(), details.bankName().trim(),
                details.accountNumber().trim(), details.accountHolderName().trim());
    }

    private static BankAccountRequest detailsOf(UserBankAccount account) {
        return new BankAccountRequest(account.getBankCode(), account.getBankName(),
                account.getAccountNumber(), account.getAccountHolderName());
    }

    private static UserBankAccount requireAccount(List<UserBankAccount> accounts, UUID id) {
        return accounts.stream().filter(account -> account.getId().equals(id)).findFirst()
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản ngân hàng"));
    }

    private static Optional<UserBankAccount> findMatching(List<UserBankAccount> accounts, BankAccountRequest details) {
        return accounts.stream().filter(account -> account.getBankCode().equals(details.bankCode())
                && account.getBankName().equals(details.bankName())
                && account.getAccountNumber().equals(details.accountNumber())).findFirst();
    }

    private static UserBankAccount newAccount(UUID userId) {
        UserBankAccount account = new UserBankAccount();
        account.setUserId(userId);
        return account;
    }

    private static void setPrimary(List<UserBankAccount> accounts, UserBankAccount account,
                                   BankAccountRequest details, Instant now) {
        accounts.forEach(saved -> saved.setPrimary(saved == account));
        account.setBankCode(details.bankCode());
        account.setBankName(details.bankName());
        account.setAccountNumber(details.accountNumber());
        account.setAccountHolderName(details.accountHolderName());
        account.setPrimary(true);
        if (account.getCreatedAt() == null) {
            account.setCreatedAt(now);
        }
        account.setUpdatedAt(now);
    }

    private static boolean sameAccount(BankAccountRequest previous, BankAccountRequest details) {
        return previous.bankCode().equalsIgnoreCase(details.bankCode())
                && previous.accountNumber().equals(details.accountNumber())
                && previous.accountHolderName().equalsIgnoreCase(details.accountHolderName());
    }

    private void recordHistory(UUID userId, UUID id, String action, BankAccountRequest previous,
                               BankAccountRequest next, Instant now) {
        UserBankAccountHistory entry = new UserBankAccountHistory();
        entry.setUserId(userId);
        entry.setBankAccountId(id);
        entry.setAction(action);
        entry.setCreatedAt(now);
        if (previous != null) {
            entry.setPreviousBankCode(previous.bankCode());
            entry.setPreviousBankName(previous.bankName());
            entry.setPreviousAccountNumber(previous.accountNumber());
            entry.setPreviousAccountHolderName(previous.accountHolderName());
        }
        if (next != null) {
            entry.setBankCode(next.bankCode());
            entry.setBankName(next.bankName());
            entry.setAccountNumber(next.accountNumber());
            entry.setAccountHolderName(next.accountHolderName());
        }
        history.save(entry);
    }
}

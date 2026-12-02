package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.request.BankAccountRequest;
import com.secondlife.secondlife.dto.response.BankAccountHistoryResponse;
import com.secondlife.secondlife.dto.response.BankAccountResponse;

import java.util.List;
import java.util.UUID;

public interface ProfileBankAccountService {
    List<BankAccountResponse> list(UUID userId);

    List<BankAccountHistoryResponse> history(UUID userId);

    UUID save(UUID userId, BankAccountRequest request);

    void edit(UUID userId, UUID id, BankAccountRequest request);

    void delete(UUID userId, UUID id);

    void initializeFromWithdrawal(UUID userId, BankAccountRequest bankDetails);
}

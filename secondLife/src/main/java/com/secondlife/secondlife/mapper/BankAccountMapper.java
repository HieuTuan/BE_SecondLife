package com.secondlife.secondlife.mapper;

import com.secondlife.secondlife.config.MapStructConfiguration;
import com.secondlife.secondlife.dto.response.BankAccountHistoryResponse;
import com.secondlife.secondlife.dto.response.BankAccountResponse;
import com.secondlife.secondlife.entity.UserBankAccount;
import com.secondlife.secondlife.entity.UserBankAccountHistory;
import lombok.RequiredArgsConstructor;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BankAccountMapper {
    private final Delegate delegate;

    public BankAccountResponse toResponse(UserBankAccount account) {
        return delegate.toResponse(account);
    }

    public BankAccountHistoryResponse toHistoryResponse(UserBankAccountHistory history) {
        return delegate.toHistoryResponse(history);
    }

    @Mapper(config = MapStructConfiguration.class)
    public interface Delegate {
        @Mapping(target = "isPrimary", source = "primary")
        BankAccountResponse toResponse(UserBankAccount account);

        BankAccountHistoryResponse toHistoryResponse(UserBankAccountHistory history);
    }
}

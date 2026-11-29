package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.dto.request.BankAccountRequest;
import com.secondlife.secondlife.dto.response.BankAccountHistoryResponse;
import com.secondlife.secondlife.dto.response.BankAccountResponse;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.ProfileBankAccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me/bank-accounts")
@PreAuthorize("isAuthenticated() and (!hasRole('INSPECTOR') or hasRole('INSPECTION_CENTER'))")
@RequiredArgsConstructor
public class ProfileBankAccountController {
    private final CurrentUserProvider currentUser;
    private final ProfileBankAccountService accounts;

    @GetMapping
    public List<BankAccountResponse> list(@AuthenticationPrincipal CustomUserDetails principal) {
        return accounts.list(currentUser.resolveUserId(principal));
    }

    @GetMapping("/history")
    public List<BankAccountHistoryResponse> history(@AuthenticationPrincipal CustomUserDetails principal) {
        return accounts.history(currentUser.resolveUserId(principal));
    }

    @PostMapping
    public UUID save(@AuthenticationPrincipal CustomUserDetails principal, @Valid @RequestBody BankAccountRequest request) {
        return accounts.save(currentUser.resolveUserId(principal), request);
    }

    @PutMapping("/{id}")
    public void edit(@AuthenticationPrincipal CustomUserDetails principal, @PathVariable UUID id,
                     @Valid @RequestBody BankAccountRequest request) {
        accounts.edit(currentUser.resolveUserId(principal), id, request);
    }

    @DeleteMapping("/{id}")
    public void delete(@AuthenticationPrincipal CustomUserDetails principal, @PathVariable UUID id) {
        accounts.delete(currentUser.resolveUserId(principal), id);
    }
}

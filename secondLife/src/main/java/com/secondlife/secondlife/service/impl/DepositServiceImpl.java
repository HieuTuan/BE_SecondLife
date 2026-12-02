package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.DepositCreateRequestDTO;
import com.secondlife.secondlife.dto.request.SePayWebhookDTO;
import com.secondlife.secondlife.dto.response.DepositResponseDTO;
import com.secondlife.secondlife.entity.DepositRequest;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.DepositStatus;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.mapper.WalletMapper;
import com.secondlife.secondlife.repository.DepositRequestRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.DepositService;
import com.secondlife.secondlife.service.FundSourceService;
import com.secondlife.secondlife.service.OrderBankPaymentService;
import com.secondlife.secondlife.service.WalletService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DepositServiceImpl implements DepositService {

    private static final DateTimeFormatter SEPAY_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final DepositRequestRepository depositRequestRepository;
    private final UserRepository userRepository;
    private final WalletService walletService;
    private final OrderBankPaymentService bankPayments;
    private final SePayTransferLedger ledger;
    private final WalletMapper walletMapper;
    private final FundSourceService fundSourceService;

    @Value("${app.sepay.bank-account-name}")
    private String bankAccountName;

    @Value("${app.sepay.bank-account-number}")
    private String bankAccountNumber;

    @Value("${app.sepay.bank-name}")
    private String bankName;

    @Override
    @Transactional
    public DepositResponseDTO createDepositRequest(UUID userId, DepositCreateRequestDTO requestDTO) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));

        DepositRequest depositRequest = new DepositRequest();
        depositRequest.setUser(user);
        depositRequest.setAmount(requestDTO.amount());

        // Generate a unique 6-digit code with prefix "SL"
        String code;
        SecureRandom random = new SecureRandom();
        do {
            int num = 100000 + random.nextInt(900000);
            code = "SCL" + num;
        } while (depositRequestRepository.existsByCode(code));

        depositRequest.setCode(code);
        depositRequestRepository.save(depositRequest);

        return walletMapper.toDepositResponse(depositRequest, bankAccountName, bankAccountNumber, bankName);
    }

    @Override
    @Transactional(readOnly = true)
    public DepositResponseDTO getDepositRequest(UUID userId, UUID requestId) {
        var request = depositRequestRepository.findByIdAndUser_IdAndOrderIdIsNull(requestId, userId)
                .orElseThrow(() -> new NotFoundException("Deposit request not found"));
        return walletMapper.toDepositResponse(request, bankAccountName, bankAccountNumber, bankName);
    }

    @Override
    @Transactional
    public void processSepayWebhook(SePayWebhookDTO webhookDTO) {
        if (!"in".equalsIgnoreCase(webhookDTO.transferType())) return;
        if(webhookDTO.accountNumber()==null || !bankAccountNumber.trim().equals(webhookDTO.accountNumber().trim()))
            throw new BadRequestException("SePay receiving bank account does not match configuration");
        String code=ledger.reference(webhookDTO);
        if(code==null) return;
        var initial=depositRequestRepository.findReferenceByCode(code);
        if(initial.isEmpty()) return;
        if(initial.get().getOrderId()!=null) {
            bankPayments.receive(initial.get().getOrderId(),webhookDTO,code);
            return;
        }

        var request=depositRequestRepository.findByIdForUpdate(initial.get().getId()).orElseThrow();
        if(!ledger.claim(webhookDTO,code)) return;
        User user = request.getUser();
        fundSourceService.recordSePayInflow(
                webhookDTO.id(),
                code,
                webhookDTO.transferAmount(),
                webhookDTO.accountNumber(),
                webhookDTO.referenceCode(),
                parseSepayOccurredAt(webhookDTO.transactionDate()),
                request.getId(),
                null,
                user != null ? user.getId() : null,
                resolveUserDisplayName(user),
                resolveUserPrimaryRole(user)
        );
        walletService.deposit(request.getUser().getId(),webhookDTO.transferAmount(),request.getId());
        request.setReceivedAmount(request.getReceivedAmount().add(webhookDTO.transferAmount()));
        request.setWalletCreditedAmount(request.getWalletCreditedAmount().add(webhookDTO.transferAmount()));
        request.setStatus(DepositStatus.COMPLETED);request.setSepayTransactionId(webhookDTO.id());
        depositRequestRepository.save(request);
    }

    private Instant parseSepayOccurredAt(String transactionDate) {
        if (transactionDate == null || transactionDate.isBlank()) {
            return Instant.now();
        }
        String trimmed = transactionDate.trim();
        try {
            return Instant.parse(trimmed);
        } catch (Exception ignored) {
            try {
                return LocalDateTime.parse(trimmed, SEPAY_DATE_FORMAT).atZone(VN_ZONE).toInstant();
            } catch (Exception ignoredAgain) {
                return Instant.now();
            }
        }
    }

    private String resolveUserDisplayName(User user) {
        if (user == null) {
            return null;
        }
        if (user.getProfile() != null && user.getProfile().getFullName() != null
                && !user.getProfile().getFullName().isBlank()) {
            return user.getProfile().getFullName().trim();
        }
        return user.getEmail();
    }

    private String resolveUserPrimaryRole(User user) {
        if (user == null) {
            return null;
        }
        if (user.hasRole("INSPECTION_CENTER")) return "INSPECTION_CENTER";
        if (user.hasRole("INSPECTOR")) return "INSPECTOR";
        if (user.hasRole("SELLER")) return "SELLER";
        if (user.hasRole("BUYER")) return "BUYER";
        return "UNKNOWN";
    }
}

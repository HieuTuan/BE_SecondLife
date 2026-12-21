package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.response.AdminBuyerTrustSummaryResponse;
import com.secondlife.secondlife.dto.response.BuyerAbuseEventResponse;
import com.secondlife.secondlife.dto.response.BuyerTrustStatusResponse;
import com.secondlife.secondlife.enums.BuyerAbuseEventType;
import com.secondlife.secondlife.enums.BuyerRiskLevel;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface BuyerTrustService {

    void assertCanCreateBankTransferOrder(UUID buyerId);

    void assertCanCreateNegotiationOffer(UUID buyerId);

    void assertCanAcceptNegotiationAsBuyer(UUID buyerId);

    void assertCanCreateInspectionRequest(UUID buyerId);

    void recordPaymentTimeoutViolation(
            UUID buyerId,
            BuyerAbuseEventType eventType,
            String referenceType,
            UUID referenceId,
            String note);

    void recordCompletedOrderReward(UUID buyerId, UUID orderId);

    BuyerTrustStatusResponse getBuyerTrustStatus(UUID buyerId);

    Page<AdminBuyerTrustSummaryResponse> searchBuyerTrustProfiles(
            BuyerRiskLevel riskLevel,
            boolean flaggedOnly,
            boolean cooldownOnly,
            String query,
            Pageable pageable);

    Page<BuyerAbuseEventResponse> getBuyerAbuseEvents(UUID userId, Pageable pageable);

    AdminBuyerTrustSummaryResponse clearCooldown(UUID adminId, UUID targetUserId, String reason);
}

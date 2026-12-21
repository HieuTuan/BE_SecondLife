package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.response.AdminBuyerTrustSummaryResponse;
import com.secondlife.secondlife.dto.response.BuyerTrustStatusResponse;
import com.secondlife.secondlife.entity.BuyerAntiSpamPolicy;
import com.secondlife.secondlife.entity.BuyerTrustProfile;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.BuyerAbuseEventType;
import com.secondlife.secondlife.enums.BuyerRiskLevel;
import com.secondlife.secondlife.enums.NegotiationStatus;
import com.secondlife.secondlife.enums.OrderPaymentMethod;
import com.secondlife.secondlife.enums.OrderStatus;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.TooManyRequestsException;
import com.secondlife.secondlife.mapper.BuyerAntiSpamMapper;
import com.secondlife.secondlife.repository.BuyerAbuseEventRepository;
import com.secondlife.secondlife.repository.BuyerTrustProfileRepository;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.repository.NegotiationRepository;
import com.secondlife.secondlife.repository.OrderRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.BuyerAntiSpamPolicyService;
import com.secondlife.secondlife.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BuyerTrustServiceImplTest {

    @Mock private BuyerAntiSpamPolicyService policyService;
    @Mock private BuyerTrustProfileRepository trustProfileRepository;
    @Mock private BuyerAbuseEventRepository abuseEventRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private NegotiationRepository negotiationRepository;
    @Mock private InspectionOrderRepository inspectionOrderRepository;
    @Mock private UserRepository userRepository;
    @Mock private BuyerAntiSpamMapper.Delegate mapperDelegate;
    @Mock private NotificationService notificationService;

    private BuyerTrustServiceImpl service;
    private BuyerAntiSpamPolicy policy;
    private UUID buyerId;

    @BeforeEach
    void setUp() {
        BuyerAntiSpamMapper mapper = new BuyerAntiSpamMapper(mapperDelegate);
        service = new BuyerTrustServiceImpl(
                policyService,
                trustProfileRepository,
                abuseEventRepository,
                orderRepository,
                negotiationRepository,
                inspectionOrderRepository,
                userRepository,
                mapper,
                notificationService);

        policy = new BuyerAntiSpamPolicy();
        policy.setMaxPendingBankTransferOrders(2);
        policy.setMaxUnpaidInspectionRequests(3);
        policy.setMaxUnpaidAcceptedNegotiations(3);
        policy.setRateLimitMaxActions(10);
        policy.setRateLimitWindowMinutes(10);
        policy.setCooldownViolationThreshold(3);
        policy.setCooldownWindowHours(24);
        policy.setCooldownDurationHours(24);
        lenient().when(policyService.getActivePolicy()).thenReturn(policy);

        buyerId = UUID.randomUUID();
    }

    @Test
    void blocksBankTransferWhenConcurrentPendingCapReached() {
        when(trustProfileRepository.findByUserId(buyerId)).thenReturn(Optional.empty());
        when(orderRepository.countByBuyerIdAndCreatedAtAfter(eq(buyerId), any())).thenReturn(1L);
        when(negotiationRepository.countByBuyerIdAndCreatedAtAfter(eq(buyerId), any())).thenReturn(0L);
        when(inspectionOrderRepository.countByBuyerIdAndCreatedAtAfter(eq(buyerId), any())).thenReturn(0L);
        when(orderRepository.countByBuyerIdAndStatusAndPaymentMethod(
                buyerId, OrderStatus.PENDING_PAYMENT, OrderPaymentMethod.BANK_TRANSFER)).thenReturn(2L);

        assertThrows(BadRequestException.class, () -> service.assertCanCreateBankTransferOrder(buyerId));
    }

    @Test
    void blocksInspectionRequestWhenRateLimitExceeded() {
        when(trustProfileRepository.findByUserId(buyerId)).thenReturn(Optional.empty());
        when(orderRepository.countByBuyerIdAndCreatedAtAfter(eq(buyerId), any())).thenReturn(4L);
        when(negotiationRepository.countByBuyerIdAndCreatedAtAfter(eq(buyerId), any())).thenReturn(4L);
        when(inspectionOrderRepository.countByBuyerIdAndCreatedAtAfter(eq(buyerId), any())).thenReturn(2L);

        assertThrows(TooManyRequestsException.class, () -> service.assertCanCreateInspectionRequest(buyerId));
    }

    @Test
    void blocksNegotiationWhenCooldownActive() {
        BuyerTrustProfile profile = new BuyerTrustProfile();
        profile.setCooldownUntil(Instant.now().plus(5, ChronoUnit.HOURS));
        when(trustProfileRepository.findByUserId(buyerId)).thenReturn(Optional.of(profile));

        assertThrows(BadRequestException.class, () -> service.assertCanCreateNegotiationOffer(buyerId));
    }

    @Test
    void triggersCooldownAndFraudFlagWhenRecentViolationsReachThreshold() {
        User buyer = new User();
        buyer.setId(buyerId);
        buyer.setEmail("buyer@test.com");

        BuyerTrustProfile profile = new BuyerTrustProfile();
        profile.setUser(buyer);
        profile.setTrustScore(70);
        profile.setConsecutiveViolations(2);

        UUID orderId = UUID.randomUUID();
        when(abuseEventRepository.existsByUserIdAndEventTypeAndReferenceId(
                buyerId, BuyerAbuseEventType.BANK_TRANSFER_EXPIRED, orderId)).thenReturn(false);
        when(trustProfileRepository.findByUserIdForUpdate(buyerId)).thenReturn(Optional.of(profile));
        when(abuseEventRepository.countRecentEvents(eq(buyerId), any(), any())).thenReturn(3L);
        when(trustProfileRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.recordPaymentTimeoutViolation(
                buyerId, BuyerAbuseEventType.BANK_TRANSFER_EXPIRED, "ORDER", orderId, "Expired VietQR");

        assertEquals(55, profile.getTrustScore());
        assertTrue(profile.isFraudFlagged());
        assertEquals(BuyerRiskLevel.HIGH_RISK, profile.getRiskLevel());
        assertNotNull(profile.getCooldownUntil());
        assertTrue(profile.isCooldownActive(Instant.now()));
    }

    @Test
    void clearCooldownResetsRestrictionAndFlag() {
        User buyer = new User();
        buyer.setId(buyerId);
        buyer.setEmail("buyer@test.com");

        BuyerTrustProfile profile = new BuyerTrustProfile();
        profile.setUser(buyer);
        profile.setTrustScore(40);
        profile.setFraudFlagged(true);
        profile.setRiskLevel(BuyerRiskLevel.HIGH_RISK);
        profile.setCooldownUntil(Instant.now().plus(12, ChronoUnit.HOURS));

        when(trustProfileRepository.findByUserIdForUpdate(buyerId)).thenReturn(Optional.of(profile));
        when(trustProfileRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AdminBuyerTrustSummaryResponse summary = service.clearCooldown(UUID.randomUUID(), buyerId, "Verified legitimate buyer");

        assertFalse(summary.cooldownActive());
        assertFalse(summary.fraudFlagged());
        assertNull(summary.cooldownUntil());
        assertEquals(70, summary.trustScore());
        assertEquals(BuyerRiskLevel.WATCH, summary.riskLevel());
        verify(abuseEventRepository).save(any());
    }

    @Test
    void getBuyerTrustStatusAlwaysKeepsWalletPurchaseAllowedDuringCooldown() {
        BuyerTrustProfile profile = new BuyerTrustProfile();
        profile.setTrustScore(55);
        profile.setRiskLevel(BuyerRiskLevel.HIGH_RISK);
        profile.setFraudFlagged(true);
        profile.setCooldownUntil(Instant.now().plus(6, ChronoUnit.HOURS));
        profile.setCooldownReason("Quá hạn 3 lần");

        when(trustProfileRepository.findByUserId(buyerId)).thenReturn(Optional.of(profile));
        when(orderRepository.countByBuyerIdAndStatusAndPaymentMethod(
                buyerId, OrderStatus.PENDING_PAYMENT, OrderPaymentMethod.BANK_TRANSFER)).thenReturn(1L);
        when(inspectionOrderRepository.countByBuyerIdAndStatusIn(eq(buyerId), any())).thenReturn(2L);
        when(negotiationRepository.countByBuyerIdAndStatusAndExpiredAtAfter(
                eq(buyerId), eq(NegotiationStatus.ACCEPTED), any())).thenReturn(1L);
        when(abuseEventRepository.countRecentEvents(eq(buyerId), any(), any())).thenReturn(3L);

        BuyerTrustStatusResponse status = service.getBuyerTrustStatus(buyerId);

        assertTrue(status.cooldownActive());
        assertTrue(status.walletPurchaseAllowed());
        assertEquals(1L, status.activePendingBankTransferOrders());
        assertEquals(2, status.maxPendingBankTransferOrders());
        assertEquals(2L, status.activeUnpaidInspectionRequests());
        assertEquals(3, status.maxUnpaidInspectionRequests());
        assertEquals(1L, status.activeUnpaidAcceptedNegotiations());
        assertEquals(3, status.maxUnpaidAcceptedNegotiations());
    }
}

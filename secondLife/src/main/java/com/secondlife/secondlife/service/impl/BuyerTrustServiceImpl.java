package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.response.AdminBuyerTrustSummaryResponse;
import com.secondlife.secondlife.dto.response.BuyerAbuseEventResponse;
import com.secondlife.secondlife.dto.response.BuyerTrustStatusResponse;
import com.secondlife.secondlife.entity.BuyerAbuseEvent;
import com.secondlife.secondlife.entity.BuyerAntiSpamPolicy;
import com.secondlife.secondlife.entity.BuyerTrustProfile;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.BuyerAbuseEventType;
import com.secondlife.secondlife.enums.BuyerRiskLevel;
import com.secondlife.secondlife.enums.NegotiationStatus;
import com.secondlife.secondlife.enums.NotificationType;
import com.secondlife.secondlife.enums.OrderPaymentMethod;
import com.secondlife.secondlife.enums.OrderStatus;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.exception.TooManyRequestsException;
import com.secondlife.secondlife.mapper.BuyerAntiSpamMapper;
import com.secondlife.secondlife.repository.BuyerAbuseEventRepository;
import com.secondlife.secondlife.repository.BuyerTrustProfileRepository;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.repository.NegotiationRepository;
import com.secondlife.secondlife.repository.OrderRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.BuyerAntiSpamPolicyService;
import com.secondlife.secondlife.service.BuyerTrustService;
import com.secondlife.secondlife.service.NotificationService;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BuyerTrustServiceImpl implements BuyerTrustService {

    private static final List<String> UNPAID_INSPECTION_STATUSES = List.of(
            "WAITING_SELLER_APPROVAL",
            "WAITING_FEE_PAYMENT"
    );

    private static final List<BuyerAbuseEventType> TIMEOUT_VIOLATION_TYPES = List.of(
            BuyerAbuseEventType.BANK_TRANSFER_EXPIRED,
            BuyerAbuseEventType.INSPECTION_FEE_EXPIRED,
            BuyerAbuseEventType.INSPECTION_FINAL_PAYMENT_EXPIRED,
            BuyerAbuseEventType.NEGOTIATION_ACCEPTED_EXPIRED
    );

    private static final int TIMEOUT_PENALTY_POINTS = 15;
    private static final int COMPLETED_ORDER_REWARD_POINTS = 5;
    private static final DateTimeFormatter VN_TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final BuyerAntiSpamPolicyService policyService;
    private final BuyerTrustProfileRepository trustProfileRepository;
    private final BuyerAbuseEventRepository abuseEventRepository;
    private final OrderRepository orderRepository;
    private final NegotiationRepository negotiationRepository;
    private final InspectionOrderRepository inspectionOrderRepository;
    private final UserRepository userRepository;
    private final BuyerAntiSpamMapper mapper;
    private final NotificationService notificationService;

    @Override
    @Transactional(readOnly = true)
    public void assertCanCreateBankTransferOrder(UUID buyerId) {
        BuyerAntiSpamPolicy policy = policyService.getActivePolicy();
        Instant now = Instant.now();
        assertNotInCooldown(buyerId, now);
        assertWithinRateLimit(buyerId, policy, now);

        long activePending = orderRepository.countByBuyerIdAndStatusAndPaymentMethod(
                buyerId, OrderStatus.PENDING_PAYMENT, OrderPaymentMethod.BANK_TRANSFER);
        if (activePending >= policy.getMaxPendingBankTransferOrders()) {
            throw new BadRequestException(
                    "Bạn đang có " + activePending + "/" + policy.getMaxPendingBankTransferOrders()
                            + " đơn chuyển khoản VietQR chờ thanh toán. Vui lòng hoàn tất hoặc hủy đơn cũ, hoặc thanh toán ngay bằng Ví SecondLife.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void assertCanCreateNegotiationOffer(UUID buyerId) {
        BuyerAntiSpamPolicy policy = policyService.getActivePolicy();
        Instant now = Instant.now();
        assertNotInCooldown(buyerId, now);
        assertWithinRateLimit(buyerId, policy, now);

        long activeAccepted = negotiationRepository.countByBuyerIdAndStatusAndExpiredAtAfter(
                buyerId, NegotiationStatus.ACCEPTED, now);
        if (activeAccepted >= policy.getMaxUnpaidAcceptedNegotiations()) {
            throw new BadRequestException(
                    "Bạn đang có " + activeAccepted + "/" + policy.getMaxUnpaidAcceptedNegotiations()
                            + " thỏa thuận chốt giá chưa thanh toán. Vui lòng hoàn tất thanh toán trước khi gửi đề xuất mới.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void assertCanAcceptNegotiationAsBuyer(UUID buyerId) {
        BuyerAntiSpamPolicy policy = policyService.getActivePolicy();
        Instant now = Instant.now();
        assertNotInCooldown(buyerId, now);

        long activeAccepted = negotiationRepository.countByBuyerIdAndStatusAndExpiredAtAfter(
                buyerId, NegotiationStatus.ACCEPTED, now);
        if (activeAccepted >= policy.getMaxUnpaidAcceptedNegotiations()) {
            throw new BadRequestException(
                    "Bạn đã đạt giới hạn " + policy.getMaxUnpaidAcceptedNegotiations()
                            + " thỏa thuận chốt giá chưa thanh toán cùng lúc. Vui lòng thanh toán đơn cũ trước.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void assertCanCreateInspectionRequest(UUID buyerId) {
        BuyerAntiSpamPolicy policy = policyService.getActivePolicy();
        Instant now = Instant.now();
        assertNotInCooldown(buyerId, now);
        assertWithinRateLimit(buyerId, policy, now);

        long activeUnpaid = inspectionOrderRepository.countByBuyerIdAndStatusIn(buyerId, UNPAID_INSPECTION_STATUSES);
        if (activeUnpaid >= policy.getMaxUnpaidInspectionRequests()) {
            throw new BadRequestException(
                    "Bạn đang có " + activeUnpaid + "/" + policy.getMaxUnpaidInspectionRequests()
                            + " yêu cầu kiểm định chưa đóng phí. Vui lòng hoàn tất hoặc hủy yêu cầu cũ trước khi tạo thêm.");
        }
    }

    @Override
    @Transactional
    public void recordPaymentTimeoutViolation(
            UUID buyerId,
            BuyerAbuseEventType eventType,
            String referenceType,
            UUID referenceId,
            String note) {
        if (buyerId == null) {
            return;
        }
        if (referenceId != null
                && abuseEventRepository.existsByUserIdAndEventTypeAndReferenceId(buyerId, eventType, referenceId)) {
            return;
        }

        BuyerAntiSpamPolicy policy = policyService.getActivePolicy();
        Instant now = Instant.now();
        BuyerTrustProfile profile = lockOrCreateProfile(buyerId, now);

        int newScore = Math.max(0, profile.getTrustScore() - TIMEOUT_PENALTY_POINTS);
        profile.setTrustScore(newScore);
        profile.setConsecutiveViolations(profile.getConsecutiveViolations() + 1);
        profile.setTotalPaymentExpirations(profile.getTotalPaymentExpirations() + 1);
        profile.setLastViolationAt(now);
        profile.setUpdatedAt(now);

        saveEvent(buyerId, eventType, referenceType, referenceId, -TIMEOUT_PENALTY_POINTS, note, null, now);

        Instant windowStart = now.minus(policy.getCooldownWindowHours(), ChronoUnit.HOURS);
        long recentViolations = abuseEventRepository.countRecentEvents(buyerId, TIMEOUT_VIOLATION_TYPES, windowStart);

        boolean triggeredCooldown = false;
        if (recentViolations >= policy.getCooldownViolationThreshold()) {
            Instant until = now.plus(policy.getCooldownDurationHours(), ChronoUnit.HOURS);
            profile.setCooldownUntil(until);
            profile.setCooldownReason(
                    "Quá hạn thanh toán " + recentViolations + " lần trong "
                            + policy.getCooldownWindowHours() + " giờ gần nhất.");
            profile.setFraudFlagged(true);
            triggeredCooldown = true;
            saveEvent(
                    buyerId,
                    BuyerAbuseEventType.COOLDOWN_TRIGGERED,
                    referenceType,
                    referenceId,
                    0,
                    "Tự động áp dụng hạn chế tạm thời " + policy.getCooldownDurationHours()
                            + " giờ (vẫn cho phép mua ngay bằng Ví).",
                    null,
                    now);
        }

        updateRiskLevel(profile);
        trustProfileRepository.save(profile);

        if (triggeredCooldown && notificationService != null) {
            notificationService.notify(
                    buyerId,
                    "Tạm hạn chế đặt chuyển khoản & kiểm định",
                    "Tài khoản của bạn tạm bị hạn chế tạo đơn VietQR, thương lượng giá và yêu cầu kiểm định đến "
                            + VN_TIME_FORMAT.format(profile.getCooldownUntil())
                            + " do quá hạn thanh toán nhiều lần. Bạn vẫn có thể mua ngay bằng Ví SecondLife.",
                    NotificationType.SYSTEM,
                    referenceId,
                    referenceType,
                    "/profile");
        }
    }

    @Override
    @Transactional
    public void recordCompletedOrderReward(UUID buyerId, UUID orderId) {
        if (buyerId == null) {
            return;
        }
        if (orderId != null
                && abuseEventRepository.existsByUserIdAndEventTypeAndReferenceId(
                        buyerId, BuyerAbuseEventType.ORDER_COMPLETED_REWARD, orderId)) {
            return;
        }

        Instant now = Instant.now();
        BuyerTrustProfile profile = lockOrCreateProfile(buyerId, now);
        int delta = Math.min(COMPLETED_ORDER_REWARD_POINTS, 100 - profile.getTrustScore());
        profile.setTrustScore(profile.getTrustScore() + delta);
        profile.setTotalCompletedOrders(profile.getTotalCompletedOrders() + 1);
        profile.setConsecutiveViolations(0);
        if (profile.getTrustScore() >= 80 && !profile.isCooldownActive(now)) {
            profile.setFraudFlagged(false);
        }
        updateRiskLevel(profile);
        profile.setUpdatedAt(now);
        trustProfileRepository.save(profile);

        if (delta > 0) {
            saveEvent(
                    buyerId,
                    BuyerAbuseEventType.ORDER_COMPLETED_REWARD,
                    "ORDER",
                    orderId,
                    delta,
                    "Hoàn tất đơn hàng thành công",
                    null,
                    now);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public BuyerTrustStatusResponse getBuyerTrustStatus(UUID buyerId) {
        BuyerAntiSpamPolicy policy = policyService.getActivePolicy();
        Instant now = Instant.now();
        BuyerTrustProfile profile = trustProfileRepository.findByUserId(buyerId).orElse(null);

        int trustScore = profile != null ? profile.getTrustScore() : 100;
        BuyerRiskLevel riskLevel = profile != null ? profile.getRiskLevel() : BuyerRiskLevel.NORMAL;
        boolean fraudFlagged = profile != null && profile.isFraudFlagged();
        boolean cooldownActive = profile != null && profile.isCooldownActive(now);
        Instant cooldownUntil = cooldownActive ? profile.getCooldownUntil() : null;
        String cooldownReason = cooldownActive ? profile.getCooldownReason() : null;

        long activePendingBank = orderRepository.countByBuyerIdAndStatusAndPaymentMethod(
                buyerId, OrderStatus.PENDING_PAYMENT, OrderPaymentMethod.BANK_TRANSFER);
        long activeUnpaidInspection = inspectionOrderRepository.countByBuyerIdAndStatusIn(
                buyerId, UNPAID_INSPECTION_STATUSES);
        long activeUnpaidNegotiations = negotiationRepository.countByBuyerIdAndStatusAndExpiredAtAfter(
                buyerId, NegotiationStatus.ACCEPTED, now);

        Instant windowStart = now.minus(policy.getCooldownWindowHours(), ChronoUnit.HOURS);
        long recentViolations = abuseEventRepository.countRecentEvents(buyerId, TIMEOUT_VIOLATION_TYPES, windowStart);

        return new BuyerTrustStatusResponse(
                trustScore,
                riskLevel,
                fraudFlagged,
                cooldownActive,
                cooldownUntil,
                cooldownReason,
                true,
                activePendingBank,
                policy.getMaxPendingBankTransferOrders(),
                activeUnpaidInspection,
                policy.getMaxUnpaidInspectionRequests(),
                activeUnpaidNegotiations,
                policy.getMaxUnpaidAcceptedNegotiations(),
                recentViolations,
                policy.getCooldownViolationThreshold()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AdminBuyerTrustSummaryResponse> searchBuyerTrustProfiles(
            BuyerRiskLevel riskLevel,
            boolean flaggedOnly,
            boolean cooldownOnly,
            String query,
            Pageable pageable) {
        Instant now = Instant.now();
        String trimmed = query != null ? query.trim().toLowerCase() : "";
        Specification<BuyerTrustProfile> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new java.util.ArrayList<>();
            if (riskLevel != null) {
                predicates.add(cb.equal(root.get("riskLevel"), riskLevel));
            }
            if (flaggedOnly) {
                predicates.add(cb.isTrue(root.get("fraudFlagged")));
            }
            if (cooldownOnly) {
                predicates.add(cb.and(
                        cb.isNotNull(root.get("cooldownUntil")),
                        cb.greaterThan(root.get("cooldownUntil"), now)
                ));
            }
            if (!trimmed.isEmpty()) {
                String pattern = "%" + trimmed + "%";
                Join<Object, Object> userJoin = root.join("user", JoinType.INNER);
                Join<Object, Object> profileJoin = userJoin.join("profile", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.like(cb.lower(userJoin.get("email")), pattern),
                        cb.like(cb.lower(cb.coalesce(profileJoin.get("fullName"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Pageable sortedPageable = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(
                        pageable.getPageNumber(),
                        pageable.getPageSize(),
                        Sort.by(
                                Sort.Order.desc("fraudFlagged"),
                                Sort.Order.asc("trustScore"),
                                Sort.Order.desc("updatedAt")));
        return trustProfileRepository.findAll(spec, sortedPageable)
                .map(profile -> mapper.toAdminSummary(profile, now));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BuyerAbuseEventResponse> getBuyerAbuseEvents(UUID userId, Pageable pageable) {
        return abuseEventRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(mapper::toEventResponse);
    }

    @Override
    @Transactional
    public AdminBuyerTrustSummaryResponse clearCooldown(UUID adminId, UUID targetUserId, String reason) {
        Instant now = Instant.now();
        BuyerTrustProfile profile = lockOrCreateProfile(targetUserId, now);
        profile.setCooldownUntil(null);
        profile.setCooldownReason(null);
        profile.setFraudFlagged(false);
        profile.setConsecutiveViolations(0);
        if (profile.getTrustScore() < 70) {
            profile.setTrustScore(70);
        }
        updateRiskLevel(profile);
        profile.setUpdatedAt(now);
        BuyerTrustProfile saved = trustProfileRepository.save(profile);

        saveEvent(
                targetUserId,
                BuyerAbuseEventType.COOLDOWN_CLEARED_BY_ADMIN,
                "USER",
                targetUserId,
                0,
                reason.trim(),
                adminId,
                now);

        if (notificationService != null) {
            notificationService.notify(
                    targetUserId,
                    "Đã gỡ hạn chế tài khoản mua hàng",
                    "Quản trị viên đã gỡ hạn chế tạm thời cho tài khoản của bạn. Bạn có thể tiếp tục thương lượng, đặt kiểm định và chuyển khoản bình thường.",
                    NotificationType.SYSTEM,
                    targetUserId,
                    "USER",
                    "/profile");
        }

        return mapper.toAdminSummary(saved, now);
    }

    private void assertNotInCooldown(UUID buyerId, Instant now) {
        BuyerTrustProfile profile = trustProfileRepository.findByUserId(buyerId).orElse(null);
        if (profile != null && profile.isCooldownActive(now)) {
            throw new BadRequestException(
                    "Tài khoản đang bị tạm hạn chế đến " + VN_TIME_FORMAT.format(profile.getCooldownUntil())
                            + " do quá hạn thanh toán nhiều lần. Bạn vẫn có thể mua ngay bằng Ví SecondLife.");
        }
    }

    private void assertWithinRateLimit(UUID buyerId, BuyerAntiSpamPolicy policy, Instant now) {
        Instant since = now.minus(policy.getRateLimitWindowMinutes(), ChronoUnit.MINUTES);
        long recentActions = orderRepository.countByBuyerIdAndCreatedAtAfter(buyerId, since)
                + negotiationRepository.countByBuyerIdAndCreatedAtAfter(buyerId, since)
                + inspectionOrderRepository.countByBuyerIdAndCreatedAtAfter(buyerId, since);
        if (recentActions >= policy.getRateLimitMaxActions()) {
            throw new TooManyRequestsException(
                    "Bạn thao tác quá nhanh (" + recentActions + "/" + policy.getRateLimitMaxActions()
                            + " lượt trong " + policy.getRateLimitWindowMinutes()
                            + " phút). Vui lòng thử lại sau ít phút.");
        }
    }

    private BuyerTrustProfile lockOrCreateProfile(UUID userId, Instant now) {
        return trustProfileRepository.findByUserIdForUpdate(userId)
                .orElseGet(() -> {
                    User user = userRepository.findById(userId)
                            .orElseThrow(() -> new NotFoundException("Không tìm thấy người dùng: " + userId));
                    BuyerTrustProfile created = new BuyerTrustProfile();
                    created.setUser(user);
                    created.setCreatedAt(now);
                    created.setUpdatedAt(now);
                    return trustProfileRepository.save(created);
                });
    }

    private void updateRiskLevel(BuyerTrustProfile profile) {
        if (profile.isFraudFlagged() || profile.getTrustScore() < 55) {
            profile.setRiskLevel(BuyerRiskLevel.HIGH_RISK);
        } else if (profile.getTrustScore() < 80 || profile.getConsecutiveViolations() >= 2) {
            profile.setRiskLevel(BuyerRiskLevel.WATCH);
        } else {
            profile.setRiskLevel(BuyerRiskLevel.NORMAL);
        }
    }

    private void saveEvent(
            UUID userId,
            BuyerAbuseEventType eventType,
            String referenceType,
            UUID referenceId,
            int scoreDelta,
            String note,
            UUID actorId,
            Instant now) {
        BuyerAbuseEvent event = new BuyerAbuseEvent();
        event.setUserId(userId);
        event.setEventType(eventType);
        event.setReferenceType(referenceType);
        event.setReferenceId(referenceId);
        event.setScoreDelta(scoreDelta);
        event.setNote(note);
        event.setActorId(actorId);
        event.setCreatedAt(now);
        abuseEventRepository.save(event);
    }
}

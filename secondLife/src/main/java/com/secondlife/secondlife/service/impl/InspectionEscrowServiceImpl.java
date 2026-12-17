package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.response.InspectionOrderResponse;
import com.secondlife.secondlife.entity.InspectionOrder;
import com.secondlife.secondlife.entity.Negotiation;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.enums.BuyerAbuseEventType;
import com.secondlife.secondlife.enums.InspectionScope;
import com.secondlife.secondlife.enums.InspectionSettlementOutcome;
import com.secondlife.secondlife.enums.NegotiationStatus;
import com.secondlife.secondlife.enums.NotificationType;
import com.secondlife.secondlife.enums.WalletTransactionReferenceType;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.exception.ForbiddenException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.mapper.InspectionOrderMapper;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.repository.NegotiationRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.BuyerTrustService;
import com.secondlife.secondlife.service.InspectionEscrowService;
import com.secondlife.secondlife.service.InspectionFeeSettlementService;
import com.secondlife.secondlife.service.NotificationService;
import com.secondlife.secondlife.service.SystemWalletService;
import com.secondlife.secondlife.service.WalletService;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
public class InspectionEscrowServiceImpl implements InspectionEscrowService {

    private final InspectionOrderRepository inspectionOrderRepository;
    private final WalletService walletService;
    private final SystemWalletService systemWallet;
    private final PostRepository postRepository;
    private final InspectionOrderMapper inspectionOrderMapper;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final InspectionFeeSettlementService feeSettlementService;
    private BuyerTrustService buyerTrustService;
    private NegotiationRepository negotiationRepository;

    @Autowired(required = false)
    public void setBuyerTrustService(BuyerTrustService buyerTrustService) {
        this.buyerTrustService = buyerTrustService;
    }

    @Autowired(required = false)
    public void setNegotiationRepository(NegotiationRepository negotiationRepository) {
        this.negotiationRepository = negotiationRepository;
    }

    public InspectionEscrowServiceImpl(InspectionOrderRepository inspectionOrderRepository,
                                       WalletService walletService,
                                       SystemWalletService systemWallet,
                                       PostRepository postRepository,
                                       InspectionOrderMapper inspectionOrderMapper,
                                       NotificationService notificationService,
                                       UserRepository userRepository,
                                       InspectionFeeSettlementService feeSettlementService) {
        this.inspectionOrderRepository = inspectionOrderRepository;
        this.walletService = walletService;
        this.systemWallet = systemWallet;
        this.postRepository = postRepository;
        this.inspectionOrderMapper = inspectionOrderMapper;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
        this.feeSettlementService = feeSettlementService;
    }

    @Override
    @Transactional
    public InspectionOrderResponse payInspectionFeeResponse(UUID userId, UUID inspectionOrderId) {
        return inspectionOrderMapper.toResponse(payInspectionFee(userId, inspectionOrderId));
    }

    @Override
    @Transactional
    public InspectionOrderResponse payInspectionFeeResponse(UUID userId, UUID inspectionOrderId, UUID preListingQuoteId) {
        return inspectionOrderMapper.toResponse(payFee(userId, inspectionOrderId, preListingQuoteId));
    }

    @Override
    @Transactional
    public InspectionOrder payInspectionFee(UUID userId, UUID inspectionOrderId) {
        return payFee(userId, inspectionOrderId, null);
    }

    private InspectionOrder payFee(UUID userId, UUID inspectionOrderId, UUID preListingQuoteId) {
        InspectionOrder order = inspectionOrderRepository.findByIdForUpdate(inspectionOrderId)
                .orElseThrow(() -> new NotFoundException("Inspection order not found"));

        if (!"WAITING_FEE_PAYMENT".equals(order.getStatus())) {
            throw new ConflictException("Đơn kiểm định không ở trạng thái chờ thanh toán phí");
        }

        if (order.getPaymentDeadline() != null && order.getPaymentDeadline().isBefore(Instant.now())) {
            throw new ConflictException("Thời hạn thanh toán phí kiểm định đã hết");
        }

        boolean isBuyer = order.getBuyer() != null && order.getBuyer().getId().equals(userId);
        boolean isSeller = order.getSeller() != null && order.getSeller().getId().equals(userId);

        if (!isBuyer && !isSeller) {
            throw new ForbiddenException("Bạn không phải là người mua hoặc người bán của đơn kiểm định này");
        }
        if (order.getPreListingQuoteId() != null && !order.getPreListingQuoteId().equals(preListingQuoteId)) {
            throw new ConflictException("Cần xác nhận mã báo giá kiểm định trước khi thanh toán");
        }

        // Lazy Locking + Pessimistic Lock: acquire DB row lock on Post before debiting wallet
        Post lockedPost = null;
        boolean isBuyerRequest = order.getInspectionScope() != InspectionScope.PRE_LISTING;
        if (order.getPost() != null) {
            lockedPost = postRepository.findByIdForUpdate(order.getPost().getId()).orElse(null);
            if (isBuyerRequest && lockedPost != null) {
                boolean alreadyReservedByThisOrder = "RESERVED".equals(lockedPost.getStatus())
                        && (order.getBuyerPaidAt() != null || order.getSellerPaidAt() != null);
                if (!"ACTIVE".equals(lockedPost.getStatus()) && !alreadyReservedByThisOrder) {
                    throw new ConflictException(
                            "Sản phẩm đã được người mua khác thanh toán hoặc đang giữ chỗ kiểm định.");
                }
            }
        }

        if (isBuyer) {
            if (order.getBuyerPaidAt() != null) {
                throw new ConflictException("Người mua đã thanh toán phí kiểm định rồi");
            }
            BigDecimal feeShare = order.getBuyerFeeShare() != null ? order.getBuyerFeeShare() : BigDecimal.ZERO;
            BigDecimal commitmentDeposit = order.getBuyerCommitmentDeposit() != null ? order.getBuyerCommitmentDeposit() : BigDecimal.ZERO;
            BigDecimal totalBuyerPayment = feeShare.add(commitmentDeposit);
            if (totalBuyerPayment.signum() > 0) {
                systemWallet.holdInspectionFee(order, true, feeShare, commitmentDeposit);
                walletService.processPayment(userId, totalBuyerPayment, order.getId(), WalletTransactionReferenceType.INSPECTION_ORDER);
            }
            order.setBuyerPaidAt(Instant.now());
        }

        if (isSeller) {
            if (order.getSellerPaidAt() != null) {
                throw new ConflictException("Người bán đã thanh toán phí kiểm định rồi");
            }
            BigDecimal amount = order.getSellerFeeShare() != null ? order.getSellerFeeShare() : BigDecimal.ZERO;
            if (amount.signum() > 0) {
                systemWallet.holdInspectionFee(order, false, amount, BigDecimal.ZERO);
                walletService.processPayment(userId, amount, order.getId(), WalletTransactionReferenceType.INSPECTION_ORDER);
            }
            order.setSellerPaidAt(Instant.now());
        }

        BigDecimal buyerDue = order.getBuyerFeeShare() == null ? BigDecimal.ZERO : order.getBuyerFeeShare();
        if (order.getBuyerCommitmentDeposit() != null) buyerDue = buyerDue.add(order.getBuyerCommitmentDeposit());
        boolean buyerDone = buyerDue.signum() == 0 || order.getBuyerPaidAt() != null;
        boolean sellerDone = (order.getSellerFeeShare() == null || order.getSellerFeeShare().compareTo(BigDecimal.ZERO) == 0) || order.getSellerPaidAt() != null;

        if (buyerDone && sellerDone) {
            order.setStatus("CONFIRMED_PENDING_DISPATCH");
            log.info("Inspection order {} fully funded and transitioned to CONFIRMED_PENDING_DISPATCH", order.getId());

            if (isBuyerRequest && lockedPost != null) {
                lockedPost.setStatus("RESERVED");
                postRepository.save(lockedPost);
                freezeLinkedNegotiationAndCancelCompeting(order, lockedPost);
            }

            if (notificationService != null && userRepository != null) {
                String postTitle = order.getPost() != null && order.getPost().getTitle() != null ? order.getPost().getTitle() : "";
                List<UUID> centerManagerIds = order.getInspectionCenter() == null
                        ? userRepository.findActiveInspectionCenterUserIds()
                        : List.of(order.getInspectionCenter().getId());
                for (UUID centerId : centerManagerIds) {
                    notificationService.notify(
                        centerId,
                        "Đơn kiểm định mới cần phân công KTV",
                        "Đơn kiểm định cho sản phẩm \"" + postTitle + "\" đã hoàn tất đóng phí và đang chờ bạn phân công Kỹ thuật viên.",
                        NotificationType.INSPECTION,
                        order.getId(),
                        "INSPECTION_ORDER",
                        "/inspector-center/orders"
                    );
                }
            }
        }

        return inspectionOrderRepository.save(order);
    }

    @Override
    @Transactional
    public void refundExpiredOrder(InspectionOrder order) {
        if (order.getPost() != null) {
            postRepository.findByIdForUpdate(order.getPost().getId());
        }
        inspectionOrderRepository.findByIdForUpdate(order.getId()).ifPresent(this::expireOrder);
    }

    private void expireOrder(InspectionOrder order) {
        if (!"WAITING_FEE_PAYMENT".equals(order.getStatus()) || order.getPaymentDeadline() == null
                || !order.getPaymentDeadline().isBefore(Instant.now())) return;

        log.info("Refunding and expiring unpaid inspection order: {}", order.getId());

        order.setStatus("PAYMENT_EXPIRED");
        inspectionOrderRepository.save(order);

        feeSettlementService.settle(order, InspectionSettlementOutcome.PAYMENT_EXPIRED, "Payment deadline expired before full payment");

        if (order.getPost() != null) {
            Post post = postRepository.findById(order.getPost().getId()).orElse(null);
            if (post != null && "RESERVED".equals(post.getStatus())) {
                post.setStatus("ACTIVE");
                postRepository.save(post);
            }
        }

        if (buyerTrustService != null
                && order.getInspectionScope() != InspectionScope.PRE_LISTING
                && order.getBuyer() != null
                && order.getBuyerPaidAt() == null) {
            buyerTrustService.recordPaymentTimeoutViolation(
                    order.getBuyer().getId(),
                    BuyerAbuseEventType.INSPECTION_FEE_EXPIRED,
                    "INSPECTION_ORDER",
                    order.getId(),
                    "Quá hạn 12 giờ đóng phí kiểm định ký quỹ");
        }
    }

    private void freezeLinkedNegotiationAndCancelCompeting(InspectionOrder fundedOrder, Post post) {
        UUID linkedNegId = fundedOrder.getNegotiation() != null ? fundedOrder.getNegotiation().getId() : null;
        if (negotiationRepository != null) {
            if (fundedOrder.getNegotiation() != null
                    && fundedOrder.getNegotiation().getStatus() == NegotiationStatus.ACCEPTED) {
                Negotiation linked = fundedOrder.getNegotiation();
                linked.setExpiredAt(Instant.now().plus(7, ChronoUnit.DAYS));
                negotiationRepository.save(linked);
            }
            List<Negotiation> competingNegotiations = negotiationRepository.findByPostIdAndStatusIn(
                    post.getId(), List.of(NegotiationStatus.PENDING, NegotiationStatus.ACCEPTED));
            for (Negotiation other : competingNegotiations) {
                if (other.getId().equals(linkedNegId)) {
                    continue;
                }
                other.setStatus(NegotiationStatus.REJECTED);
                negotiationRepository.save(other);
                if (notificationService != null && other.getBuyer() != null) {
                    notificationService.notify(
                            other.getBuyer().getId(),
                            "Đề xuất giá đã đóng",
                            "Sản phẩm \"" + post.getTitle() + "\" đã được người mua khác đóng phí kiểm định giữ chỗ.",
                            NotificationType.NEGOTIATION,
                            other.getId(),
                            "NEGOTIATION",
                            "/posts/" + post.getId());
                }
            }
        }

        List<InspectionOrder> competingInspections = inspectionOrderRepository.findByPostIdAndStatusIn(
                post.getId(), List.of("WAITING_SELLER_APPROVAL", "WAITING_FEE_PAYMENT"));
        for (InspectionOrder other : competingInspections) {
            if (other.getId().equals(fundedOrder.getId())) {
                continue;
            }
            other.setStatus("CANCELLED");
            inspectionOrderRepository.save(other);
            if (notificationService != null && other.getBuyer() != null) {
                notificationService.notify(
                        other.getBuyer().getId(),
                        "Yêu cầu kiểm định đã đóng",
                        "Sản phẩm \"" + post.getTitle() + "\" đã được người mua khác đóng phí kiểm định trước.",
                        NotificationType.INSPECTION,
                        other.getId(),
                        "INSPECTION_ORDER",
                        "/buyer/inspections/" + other.getId());
            }
        }
    }
}

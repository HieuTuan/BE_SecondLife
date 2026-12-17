package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.entity.InspectionOrder;
import com.secondlife.secondlife.entity.Negotiation;
import com.secondlife.secondlife.entity.Order;
import com.secondlife.secondlife.enums.EscrowStatus;
import com.secondlife.secondlife.enums.NegotiationStatus;
import com.secondlife.secondlife.enums.NotificationType;
import com.secondlife.secondlife.enums.OrderStatus;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.repository.NegotiationRepository;
import com.secondlife.secondlife.repository.OrderRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.BuyerTrustService;
import com.secondlife.secondlife.service.NotificationService;
import com.secondlife.secondlife.service.PaidOrderService;
import com.secondlife.secondlife.service.SellerReputationService;
import com.secondlife.secondlife.service.SystemWalletService;
import com.secondlife.secondlife.service.WalletService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.UUID;
@Service("paidOrderService")
public class PaidOrderServiceImpl implements PaidOrderService {
    private final OrderRepository orderRepository;
    private final PostRepository postRepository;
    private final NegotiationRepository negotiationRepository;
    private final WalletService walletService;
    private final SystemWalletService systemWallet;
    private final SellerReputationService reputation;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final InspectionOrderRepository inspectionOrderRepository;
    private BuyerTrustService buyerTrustService;

    public PaidOrderServiceImpl(
            OrderRepository orderRepository,
            PostRepository postRepository,
            NegotiationRepository negotiationRepository,
            WalletService walletService,
            SystemWalletService systemWallet,
            SellerReputationService reputation,
            NotificationService notificationService,
            UserRepository userRepository) {
        this(orderRepository, postRepository, negotiationRepository, walletService, systemWallet, reputation,
                notificationService, userRepository, null);
    }

    @Autowired
    public PaidOrderServiceImpl(
            OrderRepository orderRepository,
            PostRepository postRepository,
            NegotiationRepository negotiationRepository,
            WalletService walletService,
            SystemWalletService systemWallet,
            SellerReputationService reputation,
            NotificationService notificationService,
            UserRepository userRepository,
            InspectionOrderRepository inspectionOrderRepository) {
        this.orderRepository = orderRepository;
        this.postRepository = postRepository;
        this.negotiationRepository = negotiationRepository;
        this.walletService = walletService;
        this.systemWallet = systemWallet;
        this.reputation = reputation;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
        this.inspectionOrderRepository = inspectionOrderRepository;
    }

    @Autowired(required = false)
    public void setBuyerTrustService(BuyerTrustService buyerTrustService) {
        this.buyerTrustService = buyerTrustService;
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void complete(Order order,boolean useWallet) {
        complete(order, useWallet, true);
    }

    @Override
    @Transactional(propagation=Propagation.MANDATORY)
    public void complete(Order order,boolean useWallet,boolean sendNotifications) {
        var post=order.getPost(); var buyer=order.getBuyer(); UUID buyerId=buyer.getId();
        var finalPrice=order.getFinalPrice(); var negotiation=order.getNegotiation();
        order.setStatus(OrderStatus.PROCESSING); order.setEscrowStatus(EscrowStatus.HELD);
        systemWallet.hold(order);
        if (useWallet) walletService.processPayment(buyerId, finalPrice.add(order.getShippingFee()), order.getId());
        reputation.initializePaidOrder(order);
        orderRepository.save(order);

        // Update post status so it can't be bought again
        post.setStatus("SOLD");
        postRepository.save(post);

        // Cancel any unaccepted inspection proposals waiting on this post
        PendingInspectionProposalCleanup.cancelPendingProposals(
                inspectionOrderRepository,
                notificationService,
                post,
                null,
                "Tự động hủy do sản phẩm đã được người mua khác thanh toán mua ngay",
                "Sản phẩm \"" + post.getTitle() + "\" đã được người mua khác đặt mua trước khi chốt kiểm định.");

        // Update negotiation status
        UUID winningNegotiationId = negotiation != null ? negotiation.getId() : null;
        if (negotiation != null) {
            negotiation.setStatus(NegotiationStatus.COMPLETED);
            negotiationRepository.save(negotiation);
        }

        // Lazy Locking cleanup: close competing open negotiations & unpaid inspection requests on this sold post
        List<Negotiation> otherOffers = negotiationRepository.findByPostIdAndStatusIn(
                post.getId(), List.of(NegotiationStatus.PENDING, NegotiationStatus.ACCEPTED));
        for (Negotiation other : otherOffers) {
            if (other.getId().equals(winningNegotiationId)) {
                continue;
            }
            other.setStatus(NegotiationStatus.REJECTED);
            negotiationRepository.save(other);
            if (sendNotifications && notificationService != null && other.getBuyer() != null) {
                notificationService.notify(
                        other.getBuyer().getId(),
                        "Sản phẩm đã được bán",
                        "Sản phẩm \"" + post.getTitle() + "\" đã được người mua khác thanh toán.",
                        NotificationType.NEGOTIATION,
                        other.getId(),
                        "NEGOTIATION",
                        "/posts/" + post.getId());
            }
        }
        if (inspectionOrderRepository != null) {
            List<InspectionOrder> unpaidInspections = inspectionOrderRepository.findByPostIdAndStatusIn(
                    post.getId(), List.of("WAITING_SELLER_APPROVAL", "WAITING_FEE_PAYMENT"));
            for (InspectionOrder unpaid : unpaidInspections) {
                unpaid.setStatus("CANCELLED");
                inspectionOrderRepository.save(unpaid);
                if (sendNotifications && notificationService != null && unpaid.getBuyer() != null) {
                    notificationService.notify(
                            unpaid.getBuyer().getId(),
                            "Yêu cầu kiểm định đã đóng",
                            "Sản phẩm \"" + post.getTitle() + "\" đã được người mua khác thanh toán.",
                            NotificationType.INSPECTION,
                            unpaid.getId(),
                            "INSPECTION_ORDER",
                            "/buyer/inspections/" + unpaid.getId());
                }
            }
        }
        if (buyerTrustService != null) {
            buyerTrustService.recordCompletedOrderReward(buyerId, order.getId());
        }

        if (sendNotifications && notificationService != null) {
            notificationService.notifyWithEmail(
                    buyer,
                    "Đặt hàng thành công",
                    "Đơn hàng #" + order.getId() + " cho sản phẩm '" + post.getTitle() + "' đã được tạo thành công và giữ tiền ký quỹ an toàn.",
                    "ORDER",
                    order.getId(),
                    "ORDER",
                    "/buyer/orders/" + order.getId(),
                    "Xác nhận đơn hàng #" + order.getId() + " - SecondLife",
                    "Đơn hàng #" + order.getId() + " cho sản phẩm '" + post.getTitle() + "' đã được tạo thành công với tổng số tiền " + finalPrice.add(order.getShippingFee()) + " VND. Khoản tiền đang được giữ an toàn trong ví ký quỹ SecondLife."
            );
            notificationService.notifyWithEmail(
                    post.getUser(),
                    "Bạn có đơn hàng mới!",
                    "Khách hàng vừa đặt đơn hàng #" + order.getId() + " cho sản phẩm '" + post.getTitle() + "'. Vui lòng xác nhận trước " + order.getConfirmationDeadline() + ".",
                    "ORDER",
                    order.getId(),
                    "ORDER",
                    "/seller/orders/" + order.getId(),
                    "Thông báo đơn hàng mới #" + order.getId() + " - SecondLife",
                    "Bạn vừa nhận được đơn hàng mới #" + order.getId() + " cho sản phẩm '" + post.getTitle() + "'. Vui lòng truy cập hệ thống để chuẩn bị và xác nhận đơn hàng."
            );
            for (UUID staffId : userRepository.findActiveOrderReviewStaffIds()) {
                notificationService.notify(staffId,"Đơn hàng mới chờ SELLER xác nhận",
                    "Đơn hàng #"+order.getId()+" đã thanh toán, chờ người bán xác nhận trước "+order.getConfirmationDeadline(),
                    "ORDER",order.getId(),"ORDER","/staff/orders/"+order.getId());
            }
        }
    }
}

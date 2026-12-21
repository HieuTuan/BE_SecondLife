package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.common.NegotiationOfferPayloadBuilder;
import com.secondlife.secondlife.common.PageableUtils;
import com.secondlife.secondlife.dto.request.NegotiationRequestDTO;
import com.secondlife.secondlife.dto.request.SellerCounterOfferRequestDTO;
import com.secondlife.secondlife.dto.response.NegotiationResponseDTO;
import com.secondlife.secondlife.entity.Negotiation;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.NegotiationStatus;
import com.secondlife.secondlife.enums.NotificationType;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.mapper.NegotiationMapper;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.repository.NegotiationRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.BuyerTrustService;
import com.secondlife.secondlife.service.ChatService;
import com.secondlife.secondlife.service.NegotiationService;
import com.secondlife.secondlife.service.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class NegotiationServiceImpl implements NegotiationService {
    private static final String ROLE_BUYER = "BUYER";
    private static final String ROLE_SELLER = "SELLER";
    private static final BigDecimal PRICE_STEP = new BigDecimal("1000");
    private static final long DEFAULT_PENDING_TTL_HOURS = 24L;

    private static final Set<String> ALLOWED_NEGOTIATION_SORT_PROPERTIES = Set.of(
            "id", "offeredPrice", "status", "createdAt", "updatedAt", "expiredAt"
    );
    private static final Sort DEFAULT_NEGOTIATION_SORT = Sort.by(Sort.Direction.DESC, "createdAt");

    private final NegotiationMapper negotiationMapper;
    private final NegotiationRepository negotiationRepository;
    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final ChatService chatService;
    private final NotificationService notificationService;

    private final int maxRejections;
    private final long acceptedTtlHours;
    private final long pendingTtlHours;
    private BuyerTrustService buyerTrustService;
    private InspectionOrderRepository inspectionOrderRepository;

    @Autowired(required = false)
    public void setBuyerTrustService(BuyerTrustService buyerTrustService) {
        this.buyerTrustService = buyerTrustService;
    }

    @Autowired(required = false)
    public void setInspectionOrderRepository(InspectionOrderRepository inspectionOrderRepository) {
        this.inspectionOrderRepository = inspectionOrderRepository;
    }

    public NegotiationServiceImpl(NegotiationRepository negotiationRepository, PostRepository postRepository,
                                  UserRepository userRepository, ChatService chatService,
                                  int maxRejections, long acceptedTtlHours,
                                  NegotiationMapper negotiationMapper) {
        this(negotiationRepository, postRepository, userRepository, chatService, null,
                maxRejections, acceptedTtlHours, DEFAULT_PENDING_TTL_HOURS, negotiationMapper);
    }

    public NegotiationServiceImpl(NegotiationRepository negotiationRepository, PostRepository postRepository,
                                  UserRepository userRepository, ChatService chatService,
                                  int maxRejections, long acceptedTtlHours, long pendingTtlHours,
                                  NegotiationMapper negotiationMapper) {
        this(negotiationRepository, postRepository, userRepository, chatService, null,
                maxRejections, acceptedTtlHours, pendingTtlHours, negotiationMapper);
    }

    @Autowired
    public NegotiationServiceImpl(NegotiationRepository negotiationRepository, PostRepository postRepository,
                                  UserRepository userRepository, ChatService chatService,
                                  @Autowired(required = false) NotificationService notificationService,
                                  @Value("${app.negotiation.max-rejections}") int maxRejections,
                                  @Value("${app.negotiation.accepted-ttl-hours}") long acceptedTtlHours,
                                  @Value("${app.negotiation.pending-ttl-hours:24}") long pendingTtlHours,
                                  NegotiationMapper negotiationMapper) {
        if (maxRejections <= 0 || acceptedTtlHours <= 0 || pendingTtlHours <= 0) {
            throw new IllegalArgumentException("Negotiation rejection limit and TTLs must be positive");
        }
        this.negotiationMapper = negotiationMapper;
        this.negotiationRepository = negotiationRepository;
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.chatService = chatService;
        this.notificationService = notificationService;
        this.maxRejections = maxRejections;
        this.acceptedTtlHours = acceptedTtlHours;
        this.pendingTtlHours = pendingTtlHours;
    }

    @Override
    @Transactional
    public NegotiationResponseDTO createNegotiation(UUID buyerId, NegotiationRequestDTO requestDTO) {
        Post post = postRepository.findByIdForUpdate(requestDTO.postId())
                .orElseThrow(() -> new NotFoundException("Post not found"));

        if ("INACTIVE".equals(post.getStatus())) {
            throw new ConflictException("Sản phẩm đang tạm ngừng bán");
        }
        if (!"ACTIVE".equals(post.getStatus())) {
            throw new BadRequestException("Post is not active for negotiation");
        }

        if (post.getUser().getId().equals(buyerId)) {
            throw new BadRequestException("You cannot negotiate your own post");
        }

        if (buyerTrustService != null) {
            buyerTrustService.assertCanCreateNegotiationOffer(buyerId);
        }

        User buyer = userRepository.findById(buyerId)
                .orElseThrow(() -> new NotFoundException("Buyer not found"));

        if (hasActiveNonExpiredNegotiation(post, buyerId)) {
            throw new BadRequestException("You already have an active negotiation for this post");
        }
        assertNoOpenInspectionForBuyer(post, buyerId);

        BigDecimal offeredPrice = requestDTO.offeredPrice();
        validateNegotiationOffer(post, buyerId, offeredPrice, ROLE_BUYER);

        Negotiation negotiation = new Negotiation();
        negotiation.setPost(post);
        negotiation.setBuyer(buyer);
        negotiation.setOfferedPrice(offeredPrice);
        negotiation.setStatus(NegotiationStatus.PENDING);
        negotiation.setProposedByRole(ROLE_BUYER);
        negotiation.setExpiredAt(Instant.now().plus(pendingTtlHours, ChronoUnit.HOURS));

        negotiation = negotiationRepository.save(negotiation);

        sendOfferSystemMessage(negotiation);
        notifyIfNegotiationClosedAfterReject(negotiation);

        if (notificationService != null && post.getUser() != null) {
            notificationService.notify(
                    post.getUser().getId(),
                    "Đề xuất trả giá mới",
                    "Có người mua đề xuất giá " + offeredPrice + " VND cho bài đăng \"" + post.getTitle() + "\"",
                    NotificationType.NEGOTIATION,
                    negotiation.getId(),
                    "NEGOTIATION",
                    "/seller/negotiations"
            );
        }

        return negotiationMapper.toResponse(negotiation);
    }

    @Override
    @Transactional
    public NegotiationResponseDTO createSellerCounterOffer(UUID sellerId, SellerCounterOfferRequestDTO requestDTO) {
        Post post = postRepository.findByIdForUpdate(requestDTO.postId())
                .orElseThrow(() -> new NotFoundException("Post not found"));

        if (!post.getUser().getId().equals(sellerId)) {
            throw new BadRequestException("You are not the seller of this post");
        }

        if ("INACTIVE".equals(post.getStatus())) {
            throw new ConflictException("Sản phẩm đang tạm ngừng bán");
        }
        if (!"ACTIVE".equals(post.getStatus())) {
            throw new BadRequestException("Post is not active for negotiation");
        }

        UUID buyerId = requestDTO.buyerId();
        if (buyerId.equals(sellerId)) {
            throw new BadRequestException("You cannot send a counter-offer to yourself");
        }

        User buyer = userRepository.findById(buyerId)
                .orElseThrow(() -> new NotFoundException("Buyer not found"));

        if (hasActiveNonExpiredNegotiation(post, buyerId)) {
            throw new BadRequestException("There is already an active negotiation for this post and buyer");
        }
        assertNoOpenInspectionForBuyer(post, buyerId);

        BigDecimal offeredPrice = requestDTO.offeredPrice();
        validateNegotiationOffer(post, buyerId, offeredPrice, ROLE_SELLER);

        Negotiation negotiation = new Negotiation();
        negotiation.setPost(post);
        negotiation.setBuyer(buyer);
        negotiation.setOfferedPrice(offeredPrice);
        negotiation.setStatus(NegotiationStatus.PENDING);
        negotiation.setProposedByRole(ROLE_SELLER);
        negotiation.setExpiredAt(Instant.now().plus(pendingTtlHours, ChronoUnit.HOURS));

        negotiation = negotiationRepository.save(negotiation);

        sendOfferSystemMessage(negotiation);
        notifyIfNegotiationClosedAfterReject(negotiation);

        if (notificationService != null) {
            notificationService.notify(
                    buyerId,
                    "Người bán đề xuất giá mới",
                    "Người bán đề xuất mức giá " + offeredPrice + " VND cho bài đăng \"" + post.getTitle() + "\"",
                    NotificationType.NEGOTIATION,
                    negotiation.getId(),
                    "NEGOTIATION",
                    "/posts/" + post.getId()
            );
        }

        return negotiationMapper.toResponse(negotiation);
    }

    @Override
    @Transactional
    public NegotiationResponseDTO acceptNegotiation(UUID userId, UUID negotiationId) {
        Negotiation negotiation = negotiationRepository.findById(negotiationId)
                .orElseThrow(() -> new NotFoundException("Negotiation not found"));

        Post post = postRepository.findByIdForUpdate(negotiation.getPost().getId())
                .orElseThrow(() -> new NotFoundException("Post not found"));
        postRepository.refreshManaged(post);
        negotiationRepository.refreshManaged(negotiation);
        if ("INACTIVE".equals(post.getStatus())) {
            throw new ConflictException("Sản phẩm đang tạm ngừng bán");
        }
        if (!"ACTIVE".equals(post.getStatus())) {
            throw new ConflictException("Post is reserved, awaiting payment or no longer available");
        }

        boolean sellerProposed = isSellerProposed(negotiation);
        if (sellerProposed) {
            if (!negotiation.getBuyer().getId().equals(userId)) {
                throw new BadRequestException("Only the buyer can accept a seller counter-offer");
            }
        } else if (!negotiation.getPost().getUser().getId().equals(userId)) {
            throw new BadRequestException("You are not the seller of this post");
        }

        if (negotiation.getStatus() != NegotiationStatus.PENDING) {
            throw new BadRequestException("Negotiation is not in PENDING state");
        }

        expireIfPendingTimedOut(negotiation);

        if (buyerTrustService != null && negotiation.getBuyer() != null) {
            buyerTrustService.assertCanAcceptNegotiationAsBuyer(negotiation.getBuyer().getId());
        }

        negotiation.setStatus(NegotiationStatus.ACCEPTED);
        negotiation.setExpiredAt(Instant.now().plus(acceptedTtlHours, ChronoUnit.HOURS));

        negotiation = negotiationRepository.save(negotiation);

        // Lazy Locking: ACCEPTED grants a 24h private price offer for this buyer,
        // while keeping the post ACTIVE until actual payment or funded inspection escrow.
        sendOfferSystemMessage(negotiation);

        if (notificationService != null) {
            if (sellerProposed && post.getUser() != null) {
                notificationService.notify(
                        post.getUser().getId(),
                        "Đề xuất giá được chấp nhận",
                        "Người mua đã chấp nhận mức giá " + negotiation.getOfferedPrice()
                                + " VND cho bài đăng \"" + post.getTitle()
                                + "\". Sản phẩm vẫn mở bán cho đến khi người mua thanh toán hoặc đóng phí kiểm định.",
                        NotificationType.NEGOTIATION,
                        negotiation.getId(),
                        "NEGOTIATION",
                        "/seller/negotiations"
                );
            } else if (!sellerProposed && negotiation.getBuyer() != null) {
                notificationService.notify(
                        negotiation.getBuyer().getId(),
                        "Đề xuất giá được chấp nhận",
                        "Người bán đã chấp nhận mức giá " + negotiation.getOfferedPrice()
                                + " VND cho bài đăng \"" + post.getTitle()
                                + "\" (hiệu lực " + acceptedTtlHours
                                + " giờ). Sản phẩm chưa được giữ chỗ cho đến khi bạn thanh toán hoặc đóng phí kiểm định.",
                        NotificationType.NEGOTIATION,
                        negotiation.getId(),
                        "NEGOTIATION",
                        "/posts/" + post.getId()
                );
            }
        }

        return negotiationMapper.toResponse(negotiation);
    }

    @Override
    @Transactional
    public NegotiationResponseDTO rejectNegotiation(UUID userId, UUID negotiationId) {
        Negotiation negotiation = negotiationRepository.findById(negotiationId)
                .orElseThrow(() -> new NotFoundException("Negotiation not found"));

        boolean sellerProposed = isSellerProposed(negotiation);
        if (sellerProposed) {
            if (!negotiation.getBuyer().getId().equals(userId)) {
                throw new BadRequestException("Only the buyer can reject a seller counter-offer");
            }
        } else if (!negotiation.getPost().getUser().getId().equals(userId)) {
            throw new BadRequestException("You are not the seller of this post");
        }

        if (negotiation.getStatus() != NegotiationStatus.PENDING) {
            throw new BadRequestException("Negotiation is not in PENDING state");
        }

        expireIfPendingTimedOut(negotiation);

        negotiation.setStatus(NegotiationStatus.REJECTED);

        negotiation = negotiationRepository.save(negotiation);

        sendOfferSystemMessage(negotiation);
        notifyIfNegotiationClosedAfterReject(negotiation);

        if (notificationService != null) {
            if (sellerProposed && negotiation.getPost() != null && negotiation.getPost().getUser() != null) {
                notificationService.notify(
                        negotiation.getPost().getUser().getId(),
                        "Đề xuất giá bị từ chối",
                        "Người mua đã từ chối đề xuất giá cho \"" + negotiation.getPost().getTitle() + "\".",
                        NotificationType.NEGOTIATION,
                        negotiation.getId(),
                        "NEGOTIATION",
                        "/seller/negotiations"
                );
            } else if (!sellerProposed && negotiation.getBuyer() != null) {
                notificationService.notify(
                        negotiation.getBuyer().getId(),
                        "Đề xuất giá bị từ chối",
                        "Đề xuất giá cho \"" + negotiation.getPost().getTitle() + "\" đã bị từ chối.",
                        NotificationType.NEGOTIATION,
                        negotiation.getId(),
                        "NEGOTIATION",
                        "/posts/" + negotiation.getPost().getId()
                );
            }
        }

        return negotiationMapper.toResponse(negotiation);
    }

    @Override
    @Transactional
    public NegotiationResponseDTO cancelNegotiation(UUID userId, UUID negotiationId) {
        Negotiation negotiation = negotiationRepository.findById(negotiationId)
                .orElseThrow(() -> new NotFoundException("Negotiation not found"));

        boolean sellerProposed = isSellerProposed(negotiation);
        if (sellerProposed) {
            if (!negotiation.getPost().getUser().getId().equals(userId)) {
                throw new BadRequestException("Only the seller can cancel a seller counter-offer");
            }
        } else if (!negotiation.getBuyer().getId().equals(userId)) {
            throw new BadRequestException("You are not the buyer of this negotiation");
        }

        if (negotiation.getStatus() != NegotiationStatus.PENDING) {
            throw new BadRequestException("Only PENDING negotiations can be cancelled");
        }

        expireIfPendingTimedOut(negotiation);

        negotiation.setStatus(NegotiationStatus.CANCELLED);

        negotiation = negotiationRepository.save(negotiation);

        sendOfferSystemMessage(negotiation);
        notifyIfNegotiationClosedAfterReject(negotiation);

        if (notificationService != null) {
            if (sellerProposed && negotiation.getBuyer() != null) {
                notificationService.notify(
                        negotiation.getBuyer().getId(),
                        "Đề xuất giá đã bị hủy",
                        "Người bán đã hủy đề xuất giá cho bài đăng \"" + negotiation.getPost().getTitle() + "\"",
                        NotificationType.NEGOTIATION,
                        negotiation.getId(),
                        "NEGOTIATION",
                        "/posts/" + negotiation.getPost().getId()
                );
            } else if (!sellerProposed && negotiation.getPost() != null && negotiation.getPost().getUser() != null) {
                notificationService.notify(
                        negotiation.getPost().getUser().getId(),
                        "Đề xuất trả giá đã bị hủy",
                        "Người mua đã hủy đề xuất trả giá cho bài đăng \"" + negotiation.getPost().getTitle() + "\"",
                        NotificationType.NEGOTIATION,
                        negotiation.getId(),
                        "NEGOTIATION",
                        "/seller/negotiations"
                );
            }
        }

        return negotiationMapper.toResponse(negotiation);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<NegotiationResponseDTO> getBuyerNegotiations(UUID buyerId, Pageable pageable) {
        Pageable safePageable = PageableUtils.sanitize(pageable, ALLOWED_NEGOTIATION_SORT_PROPERTIES, DEFAULT_NEGOTIATION_SORT);
        return negotiationRepository.findByBuyerId(buyerId, safePageable).map(negotiationMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<NegotiationResponseDTO> getSellerNegotiations(UUID sellerId, Pageable pageable) {
        Pageable safePageable = PageableUtils.sanitize(pageable, ALLOWED_NEGOTIATION_SORT_PROPERTIES, DEFAULT_NEGOTIATION_SORT);
        return negotiationRepository.findByPostUserId(sellerId, safePageable).map(negotiationMapper::toResponse);
    }

    private void assertNoOpenInspectionForBuyer(Post post, UUID buyerId) {
        if (inspectionOrderRepository != null
                && inspectionOrderRepository.existsOpenInspectionByPostAndBuyer(post.getId(), buyerId)) {
            throw new ConflictException(
                    "Đang có yêu cầu kiểm định mở cho sản phẩm này. Vui lòng hủy yêu cầu kiểm định trước nếu muốn thương lượng lại giá.");
        }
    }

    private boolean hasActiveNonExpiredNegotiation(Post post, UUID buyerId) {
        Instant now = Instant.now();
        List<Negotiation> active = negotiationRepository.findByPostIdAndBuyerIdAndStatusIn(
                post.getId(), buyerId, List.of(NegotiationStatus.PENDING, NegotiationStatus.ACCEPTED)
        );
        boolean hasActive = false;
        for (Negotiation existing : active) {
            if (existing.getExpiredAt() != null && existing.getExpiredAt().isBefore(now)) {
                existing.setStatus(NegotiationStatus.EXPIRED);
                negotiationRepository.save(existing);
                sendOfferSystemMessage(existing);
            } else {
                hasActive = true;
            }
        }
        return hasActive;
    }

    private void validateNegotiationOffer(Post post, UUID buyerId, BigDecimal offeredPrice, String proposerRole) {
        if (offeredPrice == null || offeredPrice.compareTo(PRICE_STEP) < 0) {
            throw new BadRequestException("Mức giá đề xuất phải tối thiểu 1.000đ");
        }
        if (offeredPrice.remainder(PRICE_STEP).compareTo(BigDecimal.ZERO) != 0) {
            throw new BadRequestException("Mức giá đề xuất phải là bội số của 1.000đ");
        }

        long roleRejectedCount = negotiationRepository.countRejectedNegotiationsByRole(
                post.getId(), buyerId, proposerRole);
        if (roleRejectedCount >= maxRejections) {
            if (ROLE_SELLER.equals(proposerRole)) {
                throw new BadRequestException(
                        "Bạn đã hết số lần đề xuất giá ngược bị từ chối tối đa (" + maxRejections + " lần) với người mua này");
            }
            throw new BadRequestException(
                    "Bạn đã hết số lần đề xuất giá bị từ chối tối đa (" + maxRejections + " lần) cho sản phẩm này");
        }

        BigDecimal floor = negotiationRepository.findMaxRejectedPriceByRole(post.getId(), buyerId, ROLE_BUYER)
                .orElse(BigDecimal.ZERO);
        BigDecimal minSellerRejected = negotiationRepository.findMinRejectedPriceByRole(post.getId(), buyerId, ROLE_SELLER)
                .orElse(null);
        BigDecimal ceiling = (minSellerRejected != null && minSellerRejected.compareTo(post.getPrice()) < 0)
                ? minSellerRejected
                : post.getPrice();

        if (ceiling.subtract(floor).compareTo(PRICE_STEP) <= 0) {
            throw new BadRequestException(
                    "Thương lượng đã kết thúc do không còn khoảng giá phù hợp giữa hai bên. Người mua có thể đặt mua theo giá niêm yết.");
        }
        if (floor.compareTo(BigDecimal.ZERO) > 0 && offeredPrice.compareTo(floor) <= 0) {
            throw new BadRequestException(
                    "Mức giá đề xuất phải lớn hơn mức giá cao nhất người mua đã bị từ chối (" + formatVnd(floor) + ")");
        }
        if (offeredPrice.compareTo(ceiling) >= 0) {
            if (minSellerRejected != null && ceiling.compareTo(minSellerRejected) == 0) {
                throw new BadRequestException(
                        "Mức giá đề xuất phải thấp hơn mức giá thấp nhất người bán đã bị từ chối (" + formatVnd(ceiling) + ")");
            }
            throw new BadRequestException(
                    "Mức giá đề xuất phải thấp hơn giá niêm yết (" + formatVnd(ceiling) + ")");
        }
    }

    private void notifyIfNegotiationClosedAfterReject(Negotiation rejected) {
        if (rejected == null || rejected.getPost() == null || rejected.getBuyer() == null) {
            return;
        }
        UUID postId = rejected.getPost().getId();
        UUID buyerId = rejected.getBuyer().getId();
        BigDecimal floor = negotiationRepository.findMaxRejectedPriceByRole(postId, buyerId, ROLE_BUYER)
                .orElse(BigDecimal.ZERO);
        BigDecimal minSellerRejected = negotiationRepository.findMinRejectedPriceByRole(postId, buyerId, ROLE_SELLER)
                .orElse(null);
        BigDecimal ceiling = (minSellerRejected != null && minSellerRejected.compareTo(rejected.getPost().getPrice()) < 0)
                ? minSellerRejected
                : rejected.getPost().getPrice();
        boolean deadlocked = ceiling != null && ceiling.subtract(floor).compareTo(PRICE_STEP) <= 0;

        long buyerRejected = negotiationRepository.countRejectedNegotiationsByRole(postId, buyerId, ROLE_BUYER);
        long sellerRejected = negotiationRepository.countRejectedNegotiationsByRole(postId, buyerId, ROLE_SELLER);
        boolean bothExhausted = buyerRejected >= maxRejections && sellerRejected >= maxRejections;

        if (deadlocked || bothExhausted) {
            chatService.sendSystemMessage(
                    postId,
                    buyerId,
                    "{\"type\":\"SYSTEM\",\"message\":\"Thương lượng giá đã kết thúc do hai bên không tìm được mức giá phù hợp. Người mua vẫn có thể đặt mua theo giá niêm yết.\"}"
            );
        }
    }

    private String formatVnd(BigDecimal amount) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.forLanguageTag("vi-VN"));
        symbols.setGroupingSeparator('.');
        DecimalFormat df = new DecimalFormat("#,##0", symbols);
        return df.format(amount) + "đ";
    }

    private void expireIfPendingTimedOut(Negotiation negotiation) {
        if (negotiation.getStatus() == NegotiationStatus.PENDING
                && negotiation.getExpiredAt() != null
                && negotiation.getExpiredAt().isBefore(Instant.now())) {
            negotiation.setStatus(NegotiationStatus.EXPIRED);
            negotiationRepository.save(negotiation);
            sendOfferSystemMessage(negotiation);
            throw new BadRequestException("Đề xuất giá đã hết hạn");
        }
    }

    private boolean isSellerProposed(Negotiation negotiation) {
        return ROLE_SELLER.equalsIgnoreCase(negotiation.getProposedByRole());
    }

    private void sendOfferSystemMessage(Negotiation negotiation) {
        chatService.sendSystemMessage(
                negotiation.getPost().getId(),
                negotiation.getBuyer().getId(),
                NegotiationOfferPayloadBuilder.buildOfferPayload(negotiation)
        );
    }
}

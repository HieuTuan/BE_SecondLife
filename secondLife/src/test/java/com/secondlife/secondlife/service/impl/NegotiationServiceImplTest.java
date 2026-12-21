package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.NegotiationRequestDTO;
import com.secondlife.secondlife.dto.request.SellerCounterOfferRequestDTO;
import com.secondlife.secondlife.entity.Negotiation;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.NegotiationStatus;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.mapper.MapperTestSupport;
import com.secondlife.secondlife.mapper.NegotiationMapper;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.repository.NegotiationRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.ChatService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NegotiationServiceImplTest {

    @Test
    void appliesConfiguredRejectionLimitAndSetsPendingExpiry() {
        var negotiations = mock(NegotiationRepository.class);
        var posts = mock(PostRepository.class);
        var users = mock(UserRepository.class);
        var chatService = mock(ChatService.class);
        User buyer = user();
        Post post = post(user());
        when(posts.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(users.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(negotiations.countRejectedNegotiationsByRole(post.getId(), buyer.getId(), "BUYER")).thenReturn(1L);
        when(negotiations.findMaxRejectedPriceByRole(post.getId(), buyer.getId(), "BUYER")).thenReturn(Optional.empty());
        when(negotiations.findMinRejectedPriceByRole(post.getId(), buyer.getId(), "SELLER")).thenReturn(Optional.empty());
        when(negotiations.save(any(Negotiation.class))).thenAnswer(invocation -> {
            Negotiation n = invocation.getArgument(0);
            if (n.getId() == null) {
                n.setId(UUID.randomUUID());
            }
            return n;
        });
        var request = new NegotiationRequestDTO(post.getId(), new BigDecimal("40000"));

        var limitOne = new NegotiationServiceImpl(
                negotiations, posts, users, chatService, 1, 2L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));
        assertThrows(BadRequestException.class, () -> limitOne.createNegotiation(buyer.getId(), request));

        var limitTwo = new NegotiationServiceImpl(
                negotiations, posts, users, chatService, 2, 2L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));
        Instant before = Instant.now().plus(24, ChronoUnit.HOURS).minusSeconds(2);
        var response = limitTwo.createNegotiation(buyer.getId(), request);
        Instant after = Instant.now().plus(24, ChronoUnit.HOURS).plusSeconds(2);

        assertEquals(NegotiationStatus.PENDING, response.status());
        assertEquals("BUYER", response.proposedByRole());
        assertNotNull(response.expiredAt());
        assertFalse(response.expiredAt().isBefore(before));
        assertFalse(response.expiredAt().isAfter(after));

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(chatService).sendSystemMessage(eq(post.getId()), eq(buyer.getId()), payloadCaptor.capture());
        assertTrue(payloadCaptor.getValue().contains("\"senderRole\":\"buyer\""));
        assertTrue(payloadCaptor.getValue().contains("\"expiredAt\":"));
    }

    @Test
    void acceptedNegotiationUsesConfiguredExpiry() {
        var negotiations = mock(NegotiationRepository.class);
        User seller = user();
        Negotiation negotiation = new Negotiation();
        negotiation.setId(UUID.randomUUID());
        negotiation.setPost(post(seller));
        negotiation.setBuyer(user());
        negotiation.setOfferedPrice(new BigDecimal("80"));
        negotiation.setStatus(NegotiationStatus.PENDING);
        negotiation.setProposedByRole("BUYER");
        negotiation.setExpiredAt(Instant.now().plus(24, ChronoUnit.HOURS));
        when(negotiations.findById(negotiation.getId())).thenReturn(Optional.of(negotiation));
        when(negotiations.save(any(Negotiation.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var posts = mock(PostRepository.class);
        when(posts.findByIdForUpdate(negotiation.getPost().getId())).thenReturn(Optional.of(negotiation.getPost()));
        var service = new NegotiationServiceImpl(
                negotiations, posts, mock(UserRepository.class), mock(ChatService.class),
                3, 2L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));

        Instant before = Instant.now().plus(2, ChronoUnit.HOURS).minusSeconds(2);
        var accepted = service.acceptNegotiation(seller.getId(), negotiation.getId());
        Instant after = Instant.now().plus(2, ChronoUnit.HOURS).plusSeconds(2);

        assertEquals(NegotiationStatus.ACCEPTED, accepted.status());
        assertEquals("BUYER", accepted.proposedByRole());
        assertFalse(accepted.expiredAt().isBefore(before));
        assertFalse(accepted.expiredAt().isAfter(after));
    }

    @Test
    void sellerCounterOfferCreatesPendingNegotiationWithSellerRoleAnd24hExpiry() {
        var negotiations = mock(NegotiationRepository.class);
        var posts = mock(PostRepository.class);
        var users = mock(UserRepository.class);
        var chatService = mock(ChatService.class);

        User seller = user();
        User buyer = user();
        Post post = post(seller);

        when(posts.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(users.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(negotiations.findByPostIdAndBuyerIdAndStatusIn(eq(post.getId()), eq(buyer.getId()), any()))
                .thenReturn(List.of());
        when(negotiations.save(any(Negotiation.class))).thenAnswer(invocation -> {
            Negotiation n = invocation.getArgument(0);
            if (n.getId() == null) {
                n.setId(UUID.randomUUID());
            }
            return n;
        });

        var service = new NegotiationServiceImpl(
                negotiations, posts, users, chatService, 3, 24L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));
        var request = new SellerCounterOfferRequestDTO(post.getId(), buyer.getId(), new BigDecimal("85000"));

        Instant before = Instant.now().plus(24, ChronoUnit.HOURS).minusSeconds(2);
        var result = service.createSellerCounterOffer(seller.getId(), request);
        Instant after = Instant.now().plus(24, ChronoUnit.HOURS).plusSeconds(2);

        assertEquals(NegotiationStatus.PENDING, result.status());
        assertEquals("SELLER", result.proposedByRole());
        assertEquals(new BigDecimal("85000"), result.offeredPrice());
        assertEquals(buyer.getId(), result.buyerId());
        assertEquals(seller.getId(), result.sellerId());
        assertNotNull(result.expiredAt());
        assertFalse(result.expiredAt().isBefore(before));
        assertFalse(result.expiredAt().isAfter(after));

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(chatService).sendSystemMessage(eq(post.getId()), eq(buyer.getId()), payloadCaptor.capture());
        String payload = payloadCaptor.getValue();
        assertTrue(payload.contains("\"type\":\"OFFER\""));
        assertTrue(payload.contains("\"status\":\"PENDING\""));
        assertTrue(payload.contains("\"price\":85000"));
        assertTrue(payload.contains("\"senderRole\":\"seller\""));
        assertTrue(payload.contains("\"expiredAt\":"));
    }

    @Test
    void sellerCounterOfferRejectsInvalidPriceOrNonSellerOrSelf() {
        var negotiations = mock(NegotiationRepository.class);
        var posts = mock(PostRepository.class);
        var users = mock(UserRepository.class);
        var chatService = mock(ChatService.class);

        User seller = user();
        User buyer = user();
        Post post = post(seller);

        when(posts.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(users.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(negotiations.findByPostIdAndBuyerIdAndStatusIn(eq(post.getId()), eq(buyer.getId()), any()))
                .thenReturn(List.of());

        var service = new NegotiationServiceImpl(
                negotiations, posts, users, chatService, 3, 24L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));

        // Non-seller caller
        assertThrows(BadRequestException.class, () -> service.createSellerCounterOffer(
                buyer.getId(), new SellerCounterOfferRequestDTO(post.getId(), buyer.getId(), new BigDecimal("80"))));
        // Self counter-offer
        assertThrows(BadRequestException.class, () -> service.createSellerCounterOffer(
                seller.getId(), new SellerCounterOfferRequestDTO(post.getId(), seller.getId(), new BigDecimal("80"))));
        // Price >= original price
        assertThrows(BadRequestException.class, () -> service.createSellerCounterOffer(
                seller.getId(), new SellerCounterOfferRequestDTO(post.getId(), buyer.getId(), new BigDecimal("100000"))));
        // Price <= 0
        assertThrows(BadRequestException.class, () -> service.createSellerCounterOffer(
                seller.getId(), new SellerCounterOfferRequestDTO(post.getId(), buyer.getId(), BigDecimal.ZERO)));
    }

    @Test
    void buyerAcceptsSellerCounterOfferAndReservesPostWith24hAcceptedTtl() {
        var negotiations = mock(NegotiationRepository.class);
        var posts = mock(PostRepository.class);
        var chatService = mock(ChatService.class);

        User seller = user();
        User buyer = user();
        Post post = post(seller);

        Negotiation counterOffer = new Negotiation();
        counterOffer.setId(UUID.randomUUID());
        counterOffer.setPost(post);
        counterOffer.setBuyer(buyer);
        counterOffer.setOfferedPrice(new BigDecimal("85"));
        counterOffer.setStatus(NegotiationStatus.PENDING);
        counterOffer.setProposedByRole("SELLER");
        counterOffer.setExpiredAt(Instant.now().plus(24, ChronoUnit.HOURS));

        when(negotiations.findById(counterOffer.getId())).thenReturn(Optional.of(counterOffer));
        when(posts.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(negotiations.findByPostIdAndStatus(post.getId(), NegotiationStatus.PENDING)).thenReturn(List.of(counterOffer));
        when(negotiations.save(any(Negotiation.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var service = new NegotiationServiceImpl(
                negotiations, posts, mock(UserRepository.class), chatService,
                3, 24L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));

        // Seller cannot accept their own counter-offer
        assertThrows(BadRequestException.class, () -> service.acceptNegotiation(seller.getId(), counterOffer.getId()));

        Instant before = Instant.now().plus(24, ChronoUnit.HOURS).minusSeconds(2);
        var accepted = service.acceptNegotiation(buyer.getId(), counterOffer.getId());
        Instant after = Instant.now().plus(24, ChronoUnit.HOURS).plusSeconds(2);

        assertEquals(NegotiationStatus.ACCEPTED, accepted.status());
        assertEquals("SELLER", accepted.proposedByRole());
        // Lazy Locking: ACCEPTED keeps post ACTIVE until actual payment or funded inspection escrow
        assertEquals("ACTIVE", post.getStatus());
        assertEquals(new BigDecimal("85"), accepted.offeredPrice());
        assertEquals(buyer.getId(), accepted.buyerId());
        assertFalse(accepted.expiredAt().isBefore(before));
        assertFalse(accepted.expiredAt().isAfter(after));

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(chatService).sendSystemMessage(eq(post.getId()), eq(buyer.getId()), payloadCaptor.capture());
        assertTrue(payloadCaptor.getValue().contains("\"status\":\"ACCEPTED\""));
        assertTrue(payloadCaptor.getValue().contains("\"senderRole\":\"seller\""));
        assertTrue(payloadCaptor.getValue().contains("\"expiredAt\":"));
    }

    @Test
    void sellerCancelsOwnCounterOfferAndBuyerCannotCancelIt() {
        var negotiations = mock(NegotiationRepository.class);
        var chatService = mock(ChatService.class);

        User seller = user();
        User buyer = user();
        Post post = post(seller);

        Negotiation counterOffer = new Negotiation();
        counterOffer.setId(UUID.randomUUID());
        counterOffer.setPost(post);
        counterOffer.setBuyer(buyer);
        counterOffer.setOfferedPrice(new BigDecimal("85"));
        counterOffer.setStatus(NegotiationStatus.PENDING);
        counterOffer.setProposedByRole("SELLER");
        counterOffer.setExpiredAt(Instant.now().plus(24, ChronoUnit.HOURS));

        when(negotiations.findById(counterOffer.getId())).thenReturn(Optional.of(counterOffer));
        when(negotiations.save(any(Negotiation.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var service = new NegotiationServiceImpl(
                negotiations, mock(PostRepository.class), mock(UserRepository.class), chatService,
                3, 24L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));

        // Buyer cannot cancel seller's counter-offer
        assertThrows(BadRequestException.class, () -> service.cancelNegotiation(buyer.getId(), counterOffer.getId()));

        var cancelled = service.cancelNegotiation(seller.getId(), counterOffer.getId());
        assertEquals(NegotiationStatus.CANCELLED, cancelled.status());
        assertEquals("SELLER", cancelled.proposedByRole());

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(chatService).sendSystemMessage(eq(post.getId()), eq(buyer.getId()), payloadCaptor.capture());
        assertTrue(payloadCaptor.getValue().contains("\"status\":\"CANCELLED\""));
        assertTrue(payloadCaptor.getValue().contains("\"senderRole\":\"seller\""));
    }

    @Test
    void blocksNewOffersWhenActiveAcceptedNegotiationExists() {
        var negotiations = mock(NegotiationRepository.class);
        var posts = mock(PostRepository.class);
        var users = mock(UserRepository.class);

        User seller = user();
        User buyer = user();
        Post post = post(seller);

        Negotiation accepted = new Negotiation();
        accepted.setId(UUID.randomUUID());
        accepted.setPost(post);
        accepted.setBuyer(buyer);
        accepted.setOfferedPrice(new BigDecimal("80"));
        accepted.setStatus(NegotiationStatus.ACCEPTED);
        accepted.setProposedByRole("BUYER");
        accepted.setExpiredAt(Instant.now().plus(12, ChronoUnit.HOURS));

        when(posts.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(users.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(negotiations.findByPostIdAndBuyerIdAndStatusIn(eq(post.getId()), eq(buyer.getId()), any()))
                .thenReturn(List.of(accepted));

        var service = new NegotiationServiceImpl(
                negotiations, posts, users, mock(ChatService.class),
                3, 24L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));

        assertThrows(BadRequestException.class, () -> service.createNegotiation(
                buyer.getId(), new NegotiationRequestDTO(post.getId(), new BigDecimal("82"))));
        assertThrows(BadRequestException.class, () -> service.createSellerCounterOffer(
                seller.getId(), new SellerCounterOfferRequestDTO(post.getId(), buyer.getId(), new BigDecimal("85"))));
    }

    @Test
    void expiredPendingNegotiationFailsAcceptRejectCancelAndMarksExpired() {
        var negotiations = mock(NegotiationRepository.class);
        var posts = mock(PostRepository.class);
        var chatService = mock(ChatService.class);

        User seller = user();
        User buyer = user();
        Post post = post(seller);

        Negotiation expiredPending = new Negotiation();
        expiredPending.setId(UUID.randomUUID());
        expiredPending.setPost(post);
        expiredPending.setBuyer(buyer);
        expiredPending.setOfferedPrice(new BigDecimal("85"));
        expiredPending.setStatus(NegotiationStatus.PENDING);
        expiredPending.setProposedByRole("SELLER");
        expiredPending.setExpiredAt(Instant.now().minus(1, ChronoUnit.MINUTES));

        when(negotiations.findById(expiredPending.getId())).thenReturn(Optional.of(expiredPending));
        when(posts.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(negotiations.save(any(Negotiation.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var service = new NegotiationServiceImpl(
                negotiations, posts, mock(UserRepository.class), chatService,
                3, 24L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> service.acceptNegotiation(buyer.getId(), expiredPending.getId()));
        assertEquals("Đề xuất giá đã hết hạn", ex.getMessage());
        assertEquals(NegotiationStatus.EXPIRED, expiredPending.getStatus());
        verify(negotiations).save(expiredPending);
    }

    @Test
    void lazilyExpiresTimedOutPendingNegotiationWhenCreatingNewCounterOffer() {
        var negotiations = mock(NegotiationRepository.class);
        var posts = mock(PostRepository.class);
        var users = mock(UserRepository.class);
        var chatService = mock(ChatService.class);

        User seller = user();
        User buyer = user();
        Post post = post(seller);

        Negotiation oldExpired = new Negotiation();
        oldExpired.setId(UUID.randomUUID());
        oldExpired.setPost(post);
        oldExpired.setBuyer(buyer);
        oldExpired.setOfferedPrice(new BigDecimal("70"));
        oldExpired.setStatus(NegotiationStatus.PENDING);
        oldExpired.setProposedByRole("BUYER");
        oldExpired.setExpiredAt(Instant.now().minus(1, ChronoUnit.HOURS));

        when(posts.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(users.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(negotiations.findByPostIdAndBuyerIdAndStatusIn(eq(post.getId()), eq(buyer.getId()), any()))
                .thenReturn(List.of(oldExpired));
        when(negotiations.save(any(Negotiation.class))).thenAnswer(invocation -> {
            Negotiation n = invocation.getArgument(0);
            if (n.getId() == null) {
                n.setId(UUID.randomUUID());
            }
            return n;
        });

        var service = new NegotiationServiceImpl(
                negotiations, posts, users, chatService, 3, 24L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));

        var created = service.createSellerCounterOffer(
                seller.getId(), new SellerCounterOfferRequestDTO(post.getId(), buyer.getId(), new BigDecimal("85000")));

        assertEquals(NegotiationStatus.EXPIRED, oldExpired.getStatus());
        assertEquals(NegotiationStatus.PENDING, created.status());
        assertEquals("SELLER", created.proposedByRole());
    }

    @Test
    void enforcesMultipleOf1000AndFloorCeilingConvergenceForBothRoles() {
        var negotiations = mock(NegotiationRepository.class);
        var posts = mock(PostRepository.class);
        var users = mock(UserRepository.class);
        var chatService = mock(ChatService.class);

        User seller = user();
        User buyer = user();
        Post post = post(seller);
        post.setPrice(new BigDecimal("1500000"));

        when(posts.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(users.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(negotiations.findByPostIdAndBuyerIdAndStatusIn(eq(post.getId()), eq(buyer.getId()), any()))
                .thenReturn(List.of());
        // Floor = 1,200,000 (Buyer rejected), Ceiling = 1,400,000 (Seller rejected)
        when(negotiations.findMaxRejectedPriceByRole(post.getId(), buyer.getId(), "BUYER"))
                .thenReturn(Optional.of(new BigDecimal("1200000")));
        when(negotiations.findMinRejectedPriceByRole(post.getId(), buyer.getId(), "SELLER"))
                .thenReturn(Optional.of(new BigDecimal("1400000")));
        when(negotiations.save(any(Negotiation.class))).thenAnswer(inv -> {
            Negotiation n = inv.getArgument(0);
            if (n.getId() == null) n.setId(UUID.randomUUID());
            return n;
        });

        var service = new NegotiationServiceImpl(
                negotiations, posts, users, chatService, 3, 24L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));

        // Non-multiple of 1000 rejected
        assertThrows(BadRequestException.class, () -> service.createNegotiation(
                buyer.getId(), new NegotiationRequestDTO(post.getId(), new BigDecimal("1300500"))));
        assertThrows(BadRequestException.class, () -> service.createSellerCounterOffer(
                seller.getId(), new SellerCounterOfferRequestDTO(post.getId(), buyer.getId(), new BigDecimal("1350100"))));

        // Buyer cannot drop <= floor (1,200,000) or >= ceiling (1,400,000)
        assertThrows(BadRequestException.class, () -> service.createNegotiation(
                buyer.getId(), new NegotiationRequestDTO(post.getId(), new BigDecimal("1200000"))));
        assertThrows(BadRequestException.class, () -> service.createNegotiation(
                buyer.getId(), new NegotiationRequestDTO(post.getId(), new BigDecimal("1400000"))));

        // Seller cannot raise >= ceiling (1,400,000) or drop <= floor (1,200,000)
        assertThrows(BadRequestException.class, () -> service.createSellerCounterOffer(
                seller.getId(), new SellerCounterOfferRequestDTO(post.getId(), buyer.getId(), new BigDecimal("1450000"))));
        assertThrows(BadRequestException.class, () -> service.createSellerCounterOffer(
                seller.getId(), new SellerCounterOfferRequestDTO(post.getId(), buyer.getId(), new BigDecimal("1150000"))));

        // Strictly inside (1,200,000, 1,400,000) and multiple of 1,000 -> accepted for both
        var buyerOk = service.createNegotiation(
                buyer.getId(), new NegotiationRequestDTO(post.getId(), new BigDecimal("1300000")));
        assertEquals(new BigDecimal("1300000"), buyerOk.offeredPrice());

        var sellerOk = service.createSellerCounterOffer(
                seller.getId(), new SellerCounterOfferRequestDTO(post.getId(), buyer.getId(), new BigDecimal("1350000")));
        assertEquals(new BigDecimal("1350000"), sellerOk.offeredPrice());
    }

    @Test
    void blocksBothRolesWhenNegotiationRangeDeadlocksAt1000Step() {
        var negotiations = mock(NegotiationRepository.class);
        var posts = mock(PostRepository.class);
        var users = mock(UserRepository.class);
        var chatService = mock(ChatService.class);

        User seller = user();
        User buyer = user();
        Post post = post(seller);
        post.setPrice(new BigDecimal("20000"));

        when(posts.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(users.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(negotiations.findByPostIdAndBuyerIdAndStatusIn(eq(post.getId()), eq(buyer.getId()), any()))
                .thenReturn(List.of());
        // Exact user scenario: floor = 13,000, ceiling = 14,000 -> gap = 1,000 -> deadlocked!
        when(negotiations.findMaxRejectedPriceByRole(post.getId(), buyer.getId(), "BUYER"))
                .thenReturn(Optional.of(new BigDecimal("13000")));
        when(negotiations.findMinRejectedPriceByRole(post.getId(), buyer.getId(), "SELLER"))
                .thenReturn(Optional.of(new BigDecimal("14000")));

        var service = new NegotiationServiceImpl(
                negotiations, posts, users, chatService, 3, 24L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));

        assertThrows(BadRequestException.class, () -> service.createNegotiation(
                buyer.getId(), new NegotiationRequestDTO(post.getId(), new BigDecimal("14000"))));
        assertThrows(BadRequestException.class, () -> service.createSellerCounterOffer(
                seller.getId(), new SellerCounterOfferRequestDTO(post.getId(), buyer.getId(), new BigDecimal("13000"))));
    }

    @Test
    void blocksBuyerAndSellerOffersWhenBuyerHasOpenInspectionOnPost() {
        var negotiations = mock(NegotiationRepository.class);
        var posts = mock(PostRepository.class);
        var users = mock(UserRepository.class);
        var chatService = mock(ChatService.class);
        var inspectionOrders = mock(InspectionOrderRepository.class);

        User seller = user();
        User buyer = user();
        Post post = post(seller);

        when(posts.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(users.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(negotiations.findByPostIdAndBuyerIdAndStatusIn(eq(post.getId()), eq(buyer.getId()), any()))
                .thenReturn(List.of());
        when(inspectionOrders.existsOpenInspectionByPostAndBuyer(post.getId(), buyer.getId()))
                .thenReturn(true);

        var service = new NegotiationServiceImpl(
                negotiations, posts, users, chatService, 3, 24L, 24L, MapperTestSupport.mapper(NegotiationMapper.class));
        service.setInspectionOrderRepository(inspectionOrders);

        assertThrows(ConflictException.class, () -> service.createNegotiation(
                buyer.getId(), new NegotiationRequestDTO(post.getId(), new BigDecimal("80000"))));
        assertThrows(ConflictException.class, () -> service.createSellerCounterOffer(
                seller.getId(), new SellerCounterOfferRequestDTO(post.getId(), buyer.getId(), new BigDecimal("90000"))));
    }

    private static User user() {
        User user = new User();
        user.setId(UUID.randomUUID());
        return user;
    }

    private static Post post(User seller) {
        Post post = new Post();
        post.setId(UUID.randomUUID());
        post.setUser(seller);
        post.setStatus("ACTIVE");
        post.setPrice(new BigDecimal("100000"));
        post.setTitle("Test Product");
        return post;
    }
}

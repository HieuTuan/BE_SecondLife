package com.secondlife.secondlife.scheduler;

import com.secondlife.secondlife.entity.Negotiation;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.NegotiationStatus;
import com.secondlife.secondlife.repository.NegotiationRepository;
import com.secondlife.secondlife.repository.PostRepository;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NegotiationExpirationSchedulerTest {

    @Test
    void expiresTimedOutPendingNegotiationsAndBroadcastsOfferMessage() {
        var negotiations = mock(NegotiationRepository.class);
        var posts = mock(PostRepository.class);
        var chatService = mock(ChatService.class);

        User seller = new User();
        seller.setId(UUID.randomUUID());
        User buyer = new User();
        buyer.setId(UUID.randomUUID());
        buyer.setEmail("buyer@example.test");
        Post post = new Post();
        post.setId(UUID.randomUUID());
        post.setUser(seller);
        post.setStatus("ACTIVE");

        Negotiation pending = new Negotiation();
        pending.setId(UUID.randomUUID());
        pending.setPost(post);
        pending.setBuyer(buyer);
        pending.setOfferedPrice(new BigDecimal("850000"));
        pending.setStatus(NegotiationStatus.PENDING);
        pending.setProposedByRole("SELLER");
        pending.setExpiredAt(Instant.now().minus(1, ChronoUnit.HOURS));

        when(negotiations.findByStatusAndExpiredAtBefore(eq(NegotiationStatus.ACCEPTED), any(Instant.class)))
                .thenReturn(List.of());
        when(negotiations.findByStatusAndExpiredAtBefore(eq(NegotiationStatus.PENDING), any(Instant.class)))
                .thenReturn(List.of(pending));

        var scheduler = new NegotiationExpirationScheduler(negotiations, posts, chatService);
        scheduler.expireNegotiations();

        assertEquals(NegotiationStatus.EXPIRED, pending.getStatus());
        verify(negotiations).save(pending);

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(chatService).sendSystemMessage(eq(post.getId()), eq(buyer.getId()), payloadCaptor.capture());
        String payload = payloadCaptor.getValue();
        assertTrue(payload.contains("\"type\":\"OFFER\""));
        assertTrue(payload.contains("\"status\":\"EXPIRED\""));
        assertTrue(payload.contains("\"negotiationId\":\"" + pending.getId() + "\""));
        assertTrue(payload.contains("\"price\":850000"));
        assertTrue(payload.contains("\"senderRole\":\"seller\""));
    }

    @Test
    void expiresTimedOutAcceptedNegotiationAndRevertsReservedPost() {
        var negotiations = mock(NegotiationRepository.class);
        var posts = mock(PostRepository.class);
        var chatService = mock(ChatService.class);

        User seller = new User();
        seller.setId(UUID.randomUUID());
        User buyer = new User();
        buyer.setId(UUID.randomUUID());
        buyer.setEmail("buyer@example.test");
        Post post = new Post();
        post.setId(UUID.randomUUID());
        post.setUser(seller);
        post.setStatus("RESERVED");

        Negotiation accepted = new Negotiation();
        accepted.setId(UUID.randomUUID());
        accepted.setPost(post);
        accepted.setBuyer(buyer);
        accepted.setOfferedPrice(new BigDecimal("900000"));
        accepted.setStatus(NegotiationStatus.ACCEPTED);
        accepted.setProposedByRole("BUYER");
        accepted.setExpiredAt(Instant.now().minus(1, ChronoUnit.HOURS));

        when(negotiations.findByStatusAndExpiredAtBefore(eq(NegotiationStatus.ACCEPTED), any(Instant.class)))
                .thenReturn(List.of(accepted));
        when(negotiations.findByStatusAndExpiredAtBefore(eq(NegotiationStatus.PENDING), any(Instant.class)))
                .thenReturn(List.of());
        when(posts.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));

        var scheduler = new NegotiationExpirationScheduler(negotiations, posts, chatService);
        scheduler.expireNegotiations();

        assertEquals(NegotiationStatus.EXPIRED, accepted.getStatus());
        assertEquals("ACTIVE", post.getStatus());
        verify(negotiations).save(accepted);
        verify(posts).save(post);

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(chatService, times(2)).sendSystemMessage(eq(post.getId()), eq(buyer.getId()), payloadCaptor.capture());
        String offerPayload = payloadCaptor.getAllValues().get(1);
        assertTrue(offerPayload.contains("\"type\":\"OFFER\""));
        assertTrue(offerPayload.contains("\"status\":\"EXPIRED\""));
        assertTrue(offerPayload.contains("\"senderRole\":\"buyer\""));
    }
}

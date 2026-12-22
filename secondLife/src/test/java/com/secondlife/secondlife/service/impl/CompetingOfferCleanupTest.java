package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.entity.InspectionOrder;
import com.secondlife.secondlife.entity.Negotiation;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.NegotiationStatus;
import com.secondlife.secondlife.enums.NotificationType;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.repository.NegotiationRepository;
import com.secondlife.secondlife.service.ChatService;
import com.secondlife.secondlife.service.NotificationService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CompetingOfferCleanupTest {

    @Test
    void closeCompetingNegotiationsMarksAcceptedAndPendingAsCancelledNotRejected() {
        NegotiationRepository negRepo = mock(NegotiationRepository.class);
        NotificationService notif = mock(NotificationService.class);
        ChatService chat = mock(ChatService.class);

        UUID postId = UUID.randomUUID();
        Post post = new Post();
        post.setId(postId);
        post.setTitle("Nồi cơm Toshiba");

        UUID winningId = UUID.randomUUID();
        Negotiation winning = new Negotiation();
        winning.setId(winningId);
        winning.setStatus(NegotiationStatus.COMPLETED);

        UUID loserBuyerId = UUID.randomUUID();
        User loserBuyer = new User();
        loserBuyer.setId(loserBuyerId);

        Negotiation loserAccepted = new Negotiation();
        loserAccepted.setId(UUID.randomUUID());
        loserAccepted.setPost(post);
        loserAccepted.setBuyer(loserBuyer);
        loserAccepted.setOfferedPrice(BigDecimal.valueOf(1500000));
        loserAccepted.setProposedByRole("BUYER");
        loserAccepted.setStatus(NegotiationStatus.ACCEPTED);

        when(negRepo.findByPostIdAndStatusIn(postId, List.of(NegotiationStatus.PENDING, NegotiationStatus.ACCEPTED)))
                .thenReturn(List.of(winning, loserAccepted));

        CompetingOfferCleanup.closeCompetingNegotiations(
                negRepo,
                notif,
                chat,
                post,
                winningId,
                true,
                "Sản phẩm đã được bán",
                "Sản phẩm đã được người mua khác thanh toán.",
                "Thỏa thuận giá đã tự động đóng vì sản phẩm đã được người mua khác thanh toán trước.");

        assertEquals(NegotiationStatus.CANCELLED, loserAccepted.getStatus());
        assertEquals(NegotiationStatus.COMPLETED, winning.getStatus());
        verify(negRepo).save(loserAccepted);
        verify(negRepo, never()).save(winning);
        verify(chat).sendSystemMessage(eq(postId), eq(loserBuyerId), contains("\"status\":\"CANCELLED\""));
        verify(chat).sendSystemMessage(eq(postId), eq(loserBuyerId), contains("tự động đóng"));
        verify(notif).notify(
                eq(loserBuyerId),
                eq("Sản phẩm đã được bán"),
                eq("Sản phẩm đã được người mua khác thanh toán."),
                eq(NotificationType.NEGOTIATION),
                eq(loserAccepted.getId()),
                eq("NEGOTIATION"),
                eq("/posts/" + postId));
    }

    @Test
    void cancelCompetingUnpaidInspectionsExcludesWinner() {
        InspectionOrderRepository inspRepo = mock(InspectionOrderRepository.class);
        NotificationService notif = mock(NotificationService.class);

        UUID postId = UUID.randomUUID();
        Post post = new Post();
        post.setId(postId);
        post.setTitle("Tủ lạnh");

        UUID winnerOrderId = UUID.randomUUID();
        InspectionOrder winner = new InspectionOrder();
        winner.setId(winnerOrderId);
        winner.setStatus("CONFIRMED_PENDING_DISPATCH");

        UUID loserBuyerId = UUID.randomUUID();
        User loserBuyer = new User();
        loserBuyer.setId(loserBuyerId);
        InspectionOrder loser = new InspectionOrder();
        loser.setId(UUID.randomUUID());
        loser.setBuyer(loserBuyer);
        loser.setStatus("WAITING_FEE_PAYMENT");

        when(inspRepo.findByPostIdAndStatusIn(postId, List.of("WAITING_SELLER_APPROVAL", "WAITING_FEE_PAYMENT")))
                .thenReturn(List.of(winner, loser));

        CompetingOfferCleanup.cancelCompetingUnpaidInspections(
                inspRepo,
                notif,
                post,
                winnerOrderId,
                true,
                "Yêu cầu kiểm định đã đóng",
                "Đã có người mua khác đóng phí trước.");

        assertEquals("CANCELLED", loser.getStatus());
        assertEquals("CONFIRMED_PENDING_DISPATCH", winner.getStatus());
        verify(inspRepo).save(loser);
        verify(inspRepo, never()).save(winner);
        verify(notif).notify(eq(loserBuyerId), any(), any(), eq(NotificationType.INSPECTION), eq(loser.getId()), any(), any());
    }
}

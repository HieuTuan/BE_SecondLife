package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.common.NegotiationOfferPayloadBuilder;
import com.secondlife.secondlife.entity.InspectionOrder;
import com.secondlife.secondlife.entity.Negotiation;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.enums.NegotiationStatus;
import com.secondlife.secondlife.enums.NotificationType;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.repository.NegotiationRepository;
import com.secondlife.secondlife.service.ChatService;
import com.secondlife.secondlife.service.NotificationService;

import java.util.List;
import java.util.UUID;

/**
 * Shared Lazy Locking cleanup helper when a buyer funds an order or inspection escrow.
 */
final class CompetingOfferCleanup {

    private static final List<NegotiationStatus> OPEN_NEGOTIATION_STATUSES =
            List.of(NegotiationStatus.PENDING, NegotiationStatus.ACCEPTED);

    private static final List<String> UNPAID_INSPECTION_STATUSES =
            List.of("WAITING_SELLER_APPROVAL", "WAITING_FEE_PAYMENT");

    private CompetingOfferCleanup() {
    }

    static void closeCompetingNegotiations(
            NegotiationRepository negotiationRepository,
            NotificationService notificationService,
            ChatService chatService,
            Post post,
            UUID excludeNegotiationId,
            boolean sendNotifications,
            String notificationTitle,
            String notificationMessage,
            String chatSystemMessage) {
        if (negotiationRepository == null || post == null || post.getId() == null) {
            return;
        }
        List<Negotiation> otherOffers = negotiationRepository.findByPostIdAndStatusIn(
                post.getId(), OPEN_NEGOTIATION_STATUSES);
        if (otherOffers == null || otherOffers.isEmpty()) {
            return;
        }
        for (Negotiation other : otherOffers) {
            if (other.getId() != null && other.getId().equals(excludeNegotiationId)) {
                continue;
            }
            // Use CANCELLED (not REJECTED) so accepted/pending offers closed by another buyer's payment
            // do not appear as seller rejections or count toward rejection limits.
            other.setStatus(NegotiationStatus.CANCELLED);
            negotiationRepository.save(other);
            if (other.getBuyer() == null) {
                continue;
            }
            UUID otherBuyerId = other.getBuyer().getId();
            if (chatService != null && otherBuyerId != null) {
                chatService.sendSystemMessage(
                        post.getId(),
                        otherBuyerId,
                        NegotiationOfferPayloadBuilder.buildOfferPayload(other));
                if (chatSystemMessage != null && !chatSystemMessage.isBlank()) {
                    chatService.sendSystemMessage(
                            post.getId(),
                            otherBuyerId,
                            "{\"type\":\"SYSTEM\",\"message\":\"" + escapeJson(chatSystemMessage) + "\"}");
                }
            }
            if (sendNotifications && notificationService != null && otherBuyerId != null) {
                notificationService.notify(
                        otherBuyerId,
                        notificationTitle,
                        notificationMessage,
                        NotificationType.NEGOTIATION,
                        other.getId(),
                        "NEGOTIATION",
                        "/posts/" + post.getId());
            }
        }
    }

    static void cancelCompetingUnpaidInspections(
            InspectionOrderRepository inspectionOrderRepository,
            NotificationService notificationService,
            Post post,
            UUID excludeOrderId,
            boolean sendNotifications,
            String notificationTitle,
            String notificationMessage) {
        if (inspectionOrderRepository == null || post == null || post.getId() == null) {
            return;
        }
        List<InspectionOrder> unpaidInspections = inspectionOrderRepository.findByPostIdAndStatusIn(
                post.getId(), UNPAID_INSPECTION_STATUSES);
        if (unpaidInspections == null || unpaidInspections.isEmpty()) {
            return;
        }
        for (InspectionOrder unpaid : unpaidInspections) {
            if (unpaid.getId() != null && unpaid.getId().equals(excludeOrderId)) {
                continue;
            }
            unpaid.setStatus("CANCELLED");
            inspectionOrderRepository.save(unpaid);
            if (sendNotifications && notificationService != null && unpaid.getBuyer() != null) {
                notificationService.notify(
                        unpaid.getBuyer().getId(),
                        notificationTitle,
                        notificationMessage,
                        NotificationType.INSPECTION,
                        unpaid.getId(),
                        "INSPECTION_ORDER",
                        "/buyer/inspections/" + unpaid.getId());
            }
        }
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}

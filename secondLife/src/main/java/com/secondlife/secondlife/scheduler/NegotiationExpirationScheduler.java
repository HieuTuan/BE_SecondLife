package com.secondlife.secondlife.scheduler;

import com.secondlife.secondlife.entity.Negotiation;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.enums.NegotiationStatus;
import com.secondlife.secondlife.repository.NegotiationRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.service.ChatService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class NegotiationExpirationScheduler {

    private final NegotiationRepository negotiationRepository;
    private final PostRepository postRepository;
    private final ChatService chatService;
    @PersistenceContext private EntityManager entityManager;

    // Run every 5 minutes
    @Scheduled(fixedRate = 300000)
    @Transactional
    public void expireNegotiations() {
        Instant now = Instant.now();
        expireAcceptedNegotiations(now);
        expirePendingNegotiations(now);
    }

    private void expireAcceptedNegotiations(Instant now) {
        List<Negotiation> expiredNegotiations = negotiationRepository.findByStatusAndExpiredAtBefore(NegotiationStatus.ACCEPTED, now);

        if (expiredNegotiations.isEmpty()) {
            return;
        }

        log.info("Found {} expired ACCEPTED negotiations. Reverting post statuses.", expiredNegotiations.size());

        for (Negotiation negotiation : expiredNegotiations) {
            Post post = postRepository.findByIdForUpdate(negotiation.getPost().getId()).orElseThrow();
            if (entityManager != null) {
                entityManager.refresh(post);
                entityManager.refresh(negotiation);
            }
            // Checkout owns the reservation until its bank-payment deadline is processed.
            if ("PAYMENT_PENDING".equals(post.getStatus()) || negotiation.getStatus() != NegotiationStatus.ACCEPTED) {
                continue;
            }
            negotiation.setStatus(NegotiationStatus.EXPIRED);
            negotiationRepository.save(negotiation);

            if ("RESERVED".equals(post.getStatus())) {
                post.setStatus("ACTIVE");
                postRepository.save(post);

                // Notify seller
                chatService.sendSystemMessage(post.getId(), negotiation.getBuyer().getId(),
                        String.format("{\"type\":\"SYSTEM\", \"message\":\"The negotiation with %s has expired because they didn't check out in time. Your product is now ACTIVE again.\"}", negotiation.getBuyer().getEmail()));

                // Notify room with updated OFFER status
                chatService.sendSystemMessage(post.getId(), negotiation.getBuyer().getId(),
                        buildOfferPayload(negotiation));
            }
        }
    }

    private void expirePendingNegotiations(Instant now) {
        List<Negotiation> expiredPending = negotiationRepository.findByStatusAndExpiredAtBefore(NegotiationStatus.PENDING, now);

        if (expiredPending.isEmpty()) {
            return;
        }

        log.info("Found {} expired PENDING negotiations.", expiredPending.size());

        for (Negotiation negotiation : expiredPending) {
            if (entityManager != null) {
                entityManager.refresh(negotiation);
            }
            if (negotiation.getStatus() != NegotiationStatus.PENDING) {
                continue;
            }
            negotiation.setStatus(NegotiationStatus.EXPIRED);
            negotiationRepository.save(negotiation);

            chatService.sendSystemMessage(negotiation.getPost().getId(), negotiation.getBuyer().getId(),
                    buildOfferPayload(negotiation));
        }
    }

    private String buildOfferPayload(Negotiation negotiation) {
        String senderRole = "SELLER".equalsIgnoreCase(negotiation.getProposedByRole()) ? "seller" : "buyer";
        StringBuilder json = new StringBuilder();
        json.append("{\"type\":\"OFFER\",\"status\":\"")
                .append(negotiation.getStatus())
                .append("\",\"price\":")
                .append(negotiation.getOfferedPrice())
                .append(",\"negotiationId\":\"")
                .append(negotiation.getId())
                .append("\",\"senderRole\":\"")
                .append(senderRole)
                .append("\"");
        if (negotiation.getExpiredAt() != null) {
            json.append(",\"expiredAt\":\"").append(negotiation.getExpiredAt()).append("\"");
        }
        json.append("}");
        return json.toString();
    }
}

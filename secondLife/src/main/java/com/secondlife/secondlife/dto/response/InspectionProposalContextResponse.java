package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.util.UUID;

@Builder
public record InspectionProposalContextResponse(
    UUID postId,
    long otherPendingProposalsCount,
    boolean buyerAlreadyProposedOnPost,
    boolean buyerHasPendingNegotiation,
    boolean inspectionSupported,
    String itemName
) {
    public InspectionProposalContextResponse(
        UUID postId,
        long otherPendingProposalsCount,
        boolean buyerAlreadyProposedOnPost,
        boolean inspectionSupported,
        String itemName
    ) {
        this(postId, otherPendingProposalsCount, buyerAlreadyProposedOnPost, false, inspectionSupported, itemName);
    }
}

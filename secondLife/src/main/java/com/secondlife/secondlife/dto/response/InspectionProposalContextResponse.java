package com.secondlife.secondlife.dto.response;

import lombok.Builder;

import java.util.UUID;

@Builder
public record InspectionProposalContextResponse(
    UUID postId,
    long otherPendingProposalsCount,
    long buyerActiveInspectionCount,
    int maxActiveBuyerInspectionRequests,
    boolean buyerAlreadyProposedOnPost,
    boolean inspectionSupported,
    String itemName
) {
}

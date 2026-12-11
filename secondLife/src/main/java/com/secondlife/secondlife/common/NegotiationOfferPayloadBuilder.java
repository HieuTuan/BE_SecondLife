package com.secondlife.secondlife.common;

import com.secondlife.secondlife.entity.Negotiation;

public final class NegotiationOfferPayloadBuilder {

    private static final String ROLE_SELLER = "SELLER";

    private NegotiationOfferPayloadBuilder() {
    }

    public static String buildOfferPayload(Negotiation negotiation) {
        return buildOfferPayload(negotiation, null);
    }

    public static String buildOfferPayload(Negotiation negotiation, String statusOverride) {
        String status = statusOverride != null ? statusOverride : String.valueOf(negotiation.getStatus());
        String senderRole = ROLE_SELLER.equalsIgnoreCase(negotiation.getProposedByRole()) ? "seller" : "buyer";
        StringBuilder json = new StringBuilder();
        json.append("{\"type\":\"OFFER\",\"status\":\"")
                .append(status)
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

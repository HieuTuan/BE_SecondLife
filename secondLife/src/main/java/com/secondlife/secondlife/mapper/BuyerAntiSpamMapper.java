package com.secondlife.secondlife.mapper;

import com.secondlife.secondlife.config.MapStructConfiguration;
import com.secondlife.secondlife.dto.response.AdminBuyerTrustSummaryResponse;
import com.secondlife.secondlife.dto.response.BuyerAbuseEventResponse;
import com.secondlife.secondlife.dto.response.BuyerAntiSpamPolicyResponse;
import com.secondlife.secondlife.entity.BuyerAbuseEvent;
import com.secondlife.secondlife.entity.BuyerAntiSpamPolicy;
import com.secondlife.secondlife.entity.BuyerTrustProfile;
import lombok.RequiredArgsConstructor;
import org.mapstruct.Mapper;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@RequiredArgsConstructor
public class BuyerAntiSpamMapper {

    private final Delegate delegate;

    public BuyerAntiSpamPolicyResponse toPolicyResponse(BuyerAntiSpamPolicy policy) {
        return delegate.toPolicyResponse(policy);
    }

    public BuyerAbuseEventResponse toEventResponse(BuyerAbuseEvent event) {
        return delegate.toEventResponse(event);
    }

    public AdminBuyerTrustSummaryResponse toAdminSummary(BuyerTrustProfile profile, Instant now) {
        String email = profile.getUser() != null ? profile.getUser().getEmail() : null;
        String fullName = (profile.getUser() != null && profile.getUser().getProfile() != null)
                ? profile.getUser().getProfile().getFullName()
                : null;
        return new AdminBuyerTrustSummaryResponse(
                profile.getUser() != null ? profile.getUser().getId() : null,
                email,
                fullName,
                profile.getTrustScore(),
                profile.getRiskLevel(),
                profile.isFraudFlagged(),
                profile.isCooldownActive(now),
                profile.getCooldownUntil(),
                profile.getCooldownReason(),
                profile.getConsecutiveViolations(),
                profile.getTotalPaymentExpirations(),
                profile.getTotalCompletedOrders(),
                profile.getLastViolationAt(),
                profile.getUpdatedAt()
        );
    }

    @Mapper(config = MapStructConfiguration.class)
    public interface Delegate {
        BuyerAntiSpamPolicyResponse toPolicyResponse(BuyerAntiSpamPolicy policy);

        BuyerAbuseEventResponse toEventResponse(BuyerAbuseEvent event);
    }
}

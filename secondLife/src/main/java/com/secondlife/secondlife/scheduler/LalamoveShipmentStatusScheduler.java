package com.secondlife.secondlife.scheduler;

import com.secondlife.secondlife.exception.ShippingProviderException;
import com.secondlife.secondlife.service.ShipmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix = "app.shipping.lalamove", name = {"enabled", "status-polling-enabled"}, havingValue = "true")
public class LalamoveShipmentStatusScheduler {
    private final ShipmentService shipments;
    private Instant resumeAt = Instant.EPOCH;

    @Scheduled(fixedDelay = 3000, scheduler = "lalamoveShipmentTaskScheduler")
    public void checkShipment() {
        if (Instant.now().isBefore(resumeAt)) return;
        try {
            shipments.pollNextLalamoveShipment();
        } catch (ShippingProviderException error) {
            if (error.getUpstreamStatus() == 429) resumeAt = Instant.now().plusSeconds(60);
            log.warn("Lalamove background status check failed (upstream status {})", error.getUpstreamStatus());
        } catch (RuntimeException error) {
            log.warn("Lalamove background status check failed", error);
        }
    }
}

package com.secondlife.secondlife.scheduler;

import com.secondlife.secondlife.service.PolicyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PolicyActivationScheduler {

    private final PolicyService policyService;

    @Scheduled(fixedDelayString = "${app.policy.scheduler.interval-ms:30000}")
    public void activateScheduledPolicies() {
        try {
            int count = policyService.activateDueScheduledVersions();
            if (count > 0) {
                log.info("PolicyActivationScheduler activated {} scheduled policy version(s)", count);
            }
        } catch (RuntimeException ex) {
            log.error("Failed to activate scheduled policy versions: {}", ex.getMessage(), ex);
        }
    }
}

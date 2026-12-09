package com.secondlife.secondlife.config;

import com.secondlife.secondlife.service.FundSourceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class SePayFundSourceInitializer implements ApplicationRunner {

    private final FundSourceService fundSourceService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            fundSourceService.ensureDefaultSePaySourceAccountAndBackfill();
        } catch (Exception ex) {
            log.warn("Skipped automatic SePay fund source initialization on startup: {}", ex.getMessage());
        }
    }
}

package com.secondlife.secondlife.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "app.shipping.lalamove", name = {"enabled", "status-polling-enabled"}, havingValue = "true")
public class LalamoveShipmentSchedulingConfig {

    @Bean(defaultCandidate = false)
    ThreadPoolTaskScheduler lalamoveShipmentTaskScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("lalamove-status-");
        return scheduler;
    }
}

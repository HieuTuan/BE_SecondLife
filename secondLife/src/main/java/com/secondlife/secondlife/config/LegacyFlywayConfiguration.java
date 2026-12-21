package com.secondlife.secondlife.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.pattern.ValidatePattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class LegacyFlywayConfiguration {

    private static final Logger log = LoggerFactory.getLogger(LegacyFlywayConfiguration.class);
    private static final AppliedScript LEGACY_V77 = new AppliedScript(
            "77", "V77__cleanup_redundant_tables_and_add_missing_fks.sql", 1851285675);
    // Some branches have already applied these scripts. Version 113 was used
    // independently for terms management and delivery proof before the latter moved to V114.
    private static final Set<AppliedScript> KNOWN_APPLIED_SCRIPTS = Set.of(
            new AppliedScript("104", "V104__account_for_topup_package_revenue.sql", -77729515),
            new AppliedScript("105", "V105__set_returning_status_for_posts_awaiting_hub_return.sql", -1984584117),
            new AppliedScript("109", "V109__user_bank_account_history.sql", -632521077),
            new AppliedScript("110", "V110__wallet_withdrawal_enhancements.sql", -665332247),
            new AppliedScript("111", "V111__terms_of_service_and_policy_acceptance.sql", 907147794),
            new AppliedScript("113", "V113__terms_management_versioning_and_audit.sql", 1309711964),
            new AppliedScript("113", "V113__store_lalamove_delivery_proof.sql", 526244070),
            new AppliedScript("124", "V124__credit_purchase_revenue_and_net_profit.sql", 213771661),
            new AppliedScript("125", "V125__platform_profit_sweeps.sql", -732274137),
            new AppliedScript("130", "V130__shipment_packing_evidence.sql", -1205199165));

    @Bean
    FlywayMigrationStrategy legacyMigrationStrategy(
            @Value("${app.flyway.allow-legacy-v77:false}") boolean allowLegacyV77) {
        return flyway -> allowKnownMissingMigrations(flyway, allowLegacyV77).migrate();
    }

    Flyway allowKnownMissingMigrations(Flyway flyway, boolean allowLegacyV77) {
        List<MigrationInfo> missing = List.of(flyway.info().all()).stream()
                .filter(migration -> migration.getState() == MigrationState.MISSING_SUCCESS
                        || migration.getState() == MigrationState.MISSING_FAILED)
                .toList();
        if (missing.isEmpty() || !missing.stream().allMatch(migration -> isKnownApplied(migration, allowLegacyV77))) {
            return flyway;
        }

        var configuration = flyway.getConfiguration();
        var patterns = new ArrayList<>(List.of(configuration.getIgnoreMigrationPatterns()));
        patterns.add(ValidatePattern.fromPattern("versioned:missing"));
        log.warn("Allowing known applied migrations whose SQL files are absent: {}",
                missing.stream().map(MigrationInfo::getScript).toList());
        return Flyway.configure(configuration.getClassLoader())
                .configuration(configuration)
                .ignoreMigrationPatterns(patterns.toArray(ValidatePattern[]::new))
                .load();
    }

    private boolean isKnownApplied(MigrationInfo migration, boolean allowLegacyV77) {
        if (migration.getState() != MigrationState.MISSING_SUCCESS || migration.getVersion() == null) {
            return false;
        }
        var applied = new AppliedScript(
                migration.getVersion().getVersion(), migration.getScript(), migration.getAppliedChecksum());
        return KNOWN_APPLIED_SCRIPTS.contains(applied) || (allowLegacyV77 && LEGACY_V77.equals(applied));
    }

    private record AppliedScript(String version, String name, Integer checksum) {}
}

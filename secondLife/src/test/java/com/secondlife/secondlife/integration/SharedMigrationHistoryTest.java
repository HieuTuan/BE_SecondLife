package com.secondlife.secondlife.integration;

import com.secondlife.secondlife.config.LegacyFlywayConfiguration;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.exception.FlywayValidateException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIf("databaseAvailable")
class SharedMigrationHistoryTest {
    private static final String DATABASE_ENV = "SHARED_MIGRATION_HISTORY_TEST_JDBC_URL";
    private static final GhnTestDatabase database = new GhnTestDatabase(DATABASE_ENV);

    static boolean databaseAvailable() { return GhnTestDatabase.available(DATABASE_ENV); }
    @AfterAll static void stopOwnContainer() { database.close(); }

    @Test void validatesChatMigrationsAlreadyAppliedByTheDevBranch() {
        Flyway.configure().dataSource(database.getJdbcUrl(), database.getUsername(), database.getPassword())
                .target("27").load().migrate();
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(database.getJdbcUrl(), database.getUsername(), database.getPassword()));
        // Reproduce the applied metadata in the shared database, including its old V28 script label.
        jdbc.update("""
                INSERT INTO flyway_schema_history(installed_rank, version, description, type, script, checksum,
                    installed_by, execution_time, success)
                VALUES (28, '28', 'add chat room and message tables', 'SQL',
                            'V28__commission_rules_order_snapshots_and_settlements.sql', 1178460597, 'test', 0, true),
                       (29, '29', 'fix chat tables', 'SQL', 'V29__fix_chat_tables.sql', -379692215, 'test', 0, true),
                       (30, '30', 'add address to user profile', 'SQL', 'V30__add_address_to_user_profile.sql', -1490392398, 'test', 0, true),
                       (31, '31', 'add unique constraint to chat rooms', 'SQL', 'V31__add_unique_constraint_to_chat_rooms.sql', 1047659578, 'test', 0, true)
                """);
        var result = Flyway.configure().dataSource(database.getJdbcUrl(), database.getUsername(), database.getPassword())
                .ignoreMigrationPatterns("*:pending").load().validateWithResult();
        assertTrue(result.validationSuccessful, () -> "Applied dev migrations must remain valid: " + result.invalidMigrations);
    }

    @ParameterizedTest
    @CsvSource({
            "V113__terms_management_versioning_and_audit.sql, 1309711964, false",
            "V113__store_lalamove_delivery_proof.sql, 526244070, true"
    })
    void addsDeliveryProofWithoutChangingEitherAppliedV113(String script, int checksum, boolean hasDeliveryProof) {
        String originalUrl = database.getJdbcUrl();
        String databaseName = "secondlife_ghn_test_v113_" + UUID.randomUUID().toString().replace("-", "");
        String url = originalUrl.substring(0, originalUrl.lastIndexOf('/') + 1) + databaseName;
        String username = database.getUsername();
        String password = database.getPassword();
        var admin = new JdbcTemplate(new DriverManagerDataSource(originalUrl, username, password));
        admin.execute("CREATE DATABASE " + databaseName);
        try {
            Flyway.configure().dataSource(url, username, password).target("112").load().migrate();
            var jdbc = new JdbcTemplate(new DriverManagerDataSource(url, username, password));
            if (hasDeliveryProof) {
                jdbc.execute("""
                        ALTER TABLE shipments
                            ADD COLUMN proof_of_delivery_status VARCHAR(20),
                            ADD COLUMN proof_of_delivery_at TIMESTAMPTZ
                        """);
            }
            // Simulate the version already registered by the other checkout.
            jdbc.update("""
                    INSERT INTO flyway_schema_history(installed_rank, version, description, type, script, checksum,
                        installed_by, execution_time, success)
                    SELECT MAX(installed_rank) + 1, '113', 'previous branch migration', 'SQL', ?, ?,
                           'test', 0, true FROM flyway_schema_history
                    """, script, checksum);
            var flyway = Flyway.configure().dataSource(url, username, password).load();
            try (var context = new AnnotationConfigApplicationContext(LegacyFlywayConfiguration.class)) {
                var strategy = context.getBean(FlywayMigrationStrategy.class);
                jdbc.update("UPDATE flyway_schema_history SET checksum=? WHERE version='113'", checksum + 1);
                assertThrows(FlywayValidateException.class, () -> strategy.migrate(flyway));

                jdbc.update("UPDATE flyway_schema_history SET checksum=? WHERE version='113'", checksum);
                strategy.migrate(flyway);
                strategy.migrate(flyway);
            }
            assertEquals(script, jdbc.queryForObject(
                    "SELECT script FROM flyway_schema_history WHERE version='113'", String.class));
            assertEquals(checksum, jdbc.queryForObject(
                    "SELECT checksum FROM flyway_schema_history WHERE version='113'", Integer.class));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT count(*) FROM flyway_schema_history WHERE version='114' AND success", Integer.class));
            assertEquals(2, jdbc.queryForObject("""
                    SELECT count(*) FROM information_schema.columns
                    WHERE table_schema='public' AND table_name='shipments'
                      AND column_name IN ('proof_of_delivery_status', 'proof_of_delivery_at')
                    """, Integer.class));
        } finally {
            admin.execute("DROP DATABASE " + databaseName);
        }
    }
}

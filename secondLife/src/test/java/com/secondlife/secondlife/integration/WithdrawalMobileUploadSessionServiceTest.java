package com.secondlife.secondlife.integration;

import com.secondlife.secondlife.dto.request.BankAccountRequest;
import com.secondlife.secondlife.dto.request.CreateOrderReviewRequest;
import com.secondlife.secondlife.dto.request.UpdateOrderReviewRequest;
import com.secondlife.secondlife.dto.request.WalletWithdrawalRequest;
import com.secondlife.secondlife.dto.response.BankAccountHistoryResponse;
import com.secondlife.secondlife.dto.response.MediaUploadResponse;
import com.secondlife.secondlife.dto.response.OrderReviewResponse;
import com.secondlife.secondlife.dto.response.WalletWithdrawalResponse;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.mapper.WithdrawalMobileUploadSessionMapper;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.repository.WalletWithdrawalRepository;
import com.secondlife.secondlife.repository.WithdrawalMobileUploadSessionRepository;
import com.secondlife.secondlife.service.MediaService;
import com.secondlife.secondlife.service.NotificationService;
import com.secondlife.secondlife.service.ProfileBankAccountService;
import com.secondlife.secondlife.service.WalletService;
import com.secondlife.secondlife.service.WithdrawalMobileUploadSessionService;
import com.secondlife.secondlife.service.impl.WithdrawalMobileUploadSessionServiceImpl;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@EnabledIf("databaseAvailable")
@SpringBootTest
@TestPropertySource(locations = "classpath:application-test.properties", properties = {
        "spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=none", "app.seeder.enabled=false",
        "spring.jpa.open-in-view=false", "app.wallet.withdrawal.evidence.max-file-size-bytes=2097152"
})
class WithdrawalMobileUploadSessionServiceTest {
    private static final String DATABASE_ENV = "WITHDRAWAL_WORKFLOW_TEST_JDBC_URL";
    private static final GhnTestDatabase database = new GhnTestDatabase(DATABASE_ENV);

    static boolean databaseAvailable() {
        return GhnTestDatabase.available(DATABASE_ENV);
    }

    @DynamicPropertySource static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", database::getJdbcUrl);
        registry.add("spring.datasource.username", database::getUsername);
        registry.add("spring.datasource.password", database::getPassword);
    }

    @AfterAll static void closeDatabase() {
        database.close();
    }

    @Autowired WithdrawalMobileUploadSessionService sessions;
    @Autowired ProfileBankAccountService bankAccounts;
    @Autowired UserRepository users;
    @Autowired WalletWithdrawalRepository withdrawals;
    @Autowired WithdrawalMobileUploadSessionRepository sessionRepository;
    @Autowired WithdrawalMobileUploadSessionMapper sessionMapper;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @Autowired ObjectMapper json;
    @Autowired Validator validator;
    @MockitoSpyBean WalletService wallet;
    @MockitoBean MediaService media;
    @MockitoBean NotificationService notifications;

    @Test void staffReceiptSurvivesAnotherServiceInstanceAndRejectsConcurrentReuse() throws Exception {
        UUID staff = user();
        UUID owner = user();
        UUID id = withdrawal(owner, staff, "PROCESSING");
        var created = sessions.createSession(staff, id);
        assertNotNull(created.token());
        assertEquals("PENDING", created.status());
        assertEquals("STAFF_RECEIPT", created.purpose());
        assertEquals(1, created.maxFiles());
        assertEquals("••••4210", created.maskedAccountNumber());
        assertFalse(jdbc.queryForObject("""
                SELECT token_hash = ? FROM withdrawal_mobile_upload_sessions WHERE id = ?
                """, Boolean.class, created.token(), created.sessionId()));

        var anotherInstance = new WithdrawalMobileUploadSessionServiceImpl(withdrawals, users, wallet, media,
                sessionRepository, sessionMapper);
        var publicInfo = new TransactionTemplate(transactions)
                .execute(status -> anotherInstance.getPublicSessionInfo(created.token()));
        assertEquals(created.sessionId(), publicInfo.sessionId());
        assertEquals("PENDING", publicInfo.status());
        assertNull(publicInfo.token());

        String url = "/api/v1/wallets/withdrawals/evidence/" + id;
        doReturn(WalletWithdrawalResponse.builder().id(id).status("PROCESSING").evidenceUrl(url).build())
                .when(wallet).uploadWithdrawalEvidence(eq(staff), eq(id), any());
        MockMultipartFile file = image("receipt.jpg", "image/jpeg");
        try (var executor = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            java.util.concurrent.Callable<String> attempt = () -> {
                start.await();
                try {
                    return sessions.uploadEvidenceWithToken(created.token(), file).status();
                } catch (ConflictException expected) {
                    return "CONFLICT";
                }
            };
            var first = executor.submit(attempt);
            var second = executor.submit(attempt);
            start.countDown();
            assertEquals(java.util.Set.of("UPLOADED", "CONFLICT"),
                    java.util.Set.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)));
        }
        verify(wallet, times(1)).uploadWithdrawalEvidence(eq(staff), eq(id), any());
        assertEquals(List.of(url), sessions.getSessionStatusForStaff(staff, id, created.sessionId()).evidenceUrls());
    }

    @Test void rejectsNonProcessingWithdrawalsAndUnassignedStaff() {
        UUID staff = user();
        UUID other = user();
        UUID id = withdrawal(user(), staff, "PENDING");
        assertThrows(ConflictException.class, () -> sessions.createSession(staff, id));
        jdbc.update("UPDATE wallet_withdrawals SET status='PROCESSING' WHERE id=?", id);
        assertThrows(ConflictException.class, () -> sessions.createSession(other, id));
        assertThrows(NotFoundException.class, () -> sessions.getPublicSessionInfo("invalid-token"));
    }

    @Test void disputeUploadsPreserveOrderLimitAndPurposeAndRemoveSupersededToken() {
        UUID owner = user();
        UUID id = withdrawal(owner, null, "TRANSFERRED_AWAITING_REVIEW");
        UUID unrelated = user();
        assertThrows(ConflictException.class, () -> sessions.createUserSession(unrelated, id, "USER_DISPUTE", 2));
        var previous = sessions.createUserSession(owner, id, "DISPUTE", 2);
        var created = sessions.createUserSession(owner, id, "USER_DISPUTE", 2);
        assertThrows(NotFoundException.class, () -> sessions.getPublicSessionInfo(previous.token()));
        assertThrows(ConflictException.class,
                () -> sessions.getSessionStatusForUser(unrelated, id, created.sessionId()));
        assertEquals("USER_DISPUTE", created.purpose());
        assertEquals("PENDING", created.status());
        assertEquals(2, created.maxFiles());

        when(media.uploadImage(any(), eq("secondlife/withdrawals/disputes")))
                .thenReturn(new MediaUploadResponse("https://cdn.example/first.png", "1", "png", 3L, "first.png"))
                .thenReturn(new MediaUploadResponse("https://cdn.example/second.png", "2", "png", 3L, "second.png"));
        var first = sessions.uploadEvidenceWithToken(created.token(), image("first.png", "image/png"));
        assertEquals("PENDING", first.status());
        assertEquals(List.of("https://cdn.example/first.png"), first.evidenceUrls());
        var second = sessions.uploadEvidenceWithToken(created.token(), image("second.png", "image/png"));
        assertEquals("UPLOADED", second.status());
        assertEquals(List.of("https://cdn.example/first.png", "https://cdn.example/second.png"),
                sessions.getSessionStatusForUser(owner, id, created.sessionId()).evidenceUrls());
        assertThrows(ConflictException.class,
                () -> sessions.uploadEvidenceWithToken(created.token(), image("third.png", "image/png")));
    }

    @Test void exceptionEvidenceHonoursFileLimitAndExpiry() {
        UUID owner = user();
        UUID id = withdrawal(owner, null, "COMPLETED");
        var created = sessions.createUserSession(owner, id, "EXCEPTION", 1);
        assertEquals("USER_EXCEPTION", created.purpose());
        assertEquals(2097152L, created.maxFileSizeBytes());
        var tooBig = new MockMultipartFile("file", "big.jpg", "image/jpeg", new byte[2097153]);
        var error = assertThrows(BadRequestException.class,
                () -> sessions.uploadEvidenceWithToken(created.token(), tooBig));
        assertTrue(error.getMessage().contains("2 MB"));

        jdbc.update("UPDATE withdrawal_mobile_upload_sessions SET expires_at=now()-interval '1 second' WHERE id=?",
                created.sessionId());
        assertEquals("EXPIRED", sessions.getSessionStatusForUser(owner, id, created.sessionId()).status());
        assertThrows(NotFoundException.class,
                () -> sessions.uploadEvidenceWithToken(created.token(), image("small.png", "image/png")));

        var withoutPolling = sessions.createUserSession(owner, id, "EXCEPTION", 1);
        jdbc.update("UPDATE withdrawal_mobile_upload_sessions SET expires_at=now()-interval '1 second' WHERE id=?",
                withoutPolling.sessionId());
        assertThrows(BadRequestException.class,
                () -> sessions.uploadEvidenceWithToken(withoutPolling.token(), image("small.png", "image/png")));
        assertThrows(NotFoundException.class, () -> sessions.getPublicSessionInfo(withoutPolling.token()));
        jdbc.update("UPDATE withdrawal_mobile_upload_sessions SET retain_until=now()-interval '1 second' WHERE id=?",
                withoutPolling.sessionId());
        sessions.cleanupExpiredSessions();
        assertFalse(sessionRepository.existsById(withoutPolling.sessionId()));
    }

    @Test void backfillsLatestLegacyWithdrawalAndKeepsExplicitDeletionOnRead() {
        UUID owner = user();
        UUID historical = withdrawal(owner, null, "COMPLETED");
        withdrawal(owner, null, "TRANSFER_FAILED");
        jdbc.update("UPDATE wallet_withdrawals SET account_number='111111', created_at=now()-interval '1 day' WHERE id=?",
                historical);
        UUID removed = user();
        withdrawal(removed, null, "COMPLETED");
        bankAccounts.delete(removed, bankAccounts.save(removed, new BankAccountRequest("MB", "MB Bank", "123456", "NGUYEN VAN A")));

        var migration = new ResourceDatabasePopulator(new ClassPathResource("db/migration/V115__backfill_profile_bank_accounts.sql"));
        migration.execute(dataSource);
        migration.execute(dataSource);
        var account = bankAccounts.list(owner).getFirst();
        assertEquals("14200414210", account.accountNumber());
        assertTrue(json.valueToTree(account).path("isPrimary").asBoolean());
        assertEquals(List.of("MIGRATION_BACKFILL"), bankAccounts.history(owner).stream().map(BankAccountHistoryResponse::action).toList());
        assertTrue(bankAccounts.list(removed).isEmpty());
    }

    @Test void firstWithdrawalInitializesAccountAndCrudKeepsOwnershipAndHistory() {
        UUID owner = user();
        jdbc.update("INSERT INTO user_wallets(id,user_id,balance,created_at,updated_at) VALUES (?,?,200000,now(),now())",
                UUID.randomUUID(), owner);
        var withdrawal = wallet.requestWithdrawal(owner,
                new WalletWithdrawalRequest(new BigDecimal("10000"), "TPB", "14200414210", "NGUYEN VAN A", "TPBank"));
        assertEquals("PENDING", withdrawal.status());
        var first = bankAccounts.list(owner).getFirst();
        assertTrue(first.isPrimary());
        assertEquals("MIGRATION_BACKFILL", bankAccounts.history(owner).getFirst().action());

        var secondRequest = new BankAccountRequest("MB", "MB Bank", "1234567", "NGUYEN VAN A");
        UUID second = bankAccounts.save(owner, secondRequest);
        assertEquals(second, bankAccounts.save(owner, secondRequest));
        assertEquals("REPLACED", bankAccounts.history(owner).getFirst().action());
        assertEquals(2, bankAccounts.history(owner).size());
        assertThrows(NotFoundException.class, () -> bankAccounts.edit(user(), second, secondRequest));

        bankAccounts.edit(owner, first.id(), new BankAccountRequest("TPB", "TPBank", "7654321", "NGUYEN VAN A"));
        assertEquals(first.id(), bankAccounts.list(owner).getFirst().id());
        bankAccounts.delete(owner, first.id());
        assertEquals(second, bankAccounts.list(owner).getFirst().id());
        assertTrue(bankAccounts.list(owner).getFirst().isPrimary());
        bankAccounts.delete(owner, second);
        assertTrue(bankAccounts.list(owner).isEmpty());
        assertEquals("DELETED", bankAccounts.history(owner).getFirst().action());
    }

    @Test void reviewRecordsKeepJsonFieldsAndValidation() {
        var create = json.readValue("""
                {"rating": 5, "comment": "Tốt", "tags": ["clean"], "photos": ["https://image.example/1"]}
                """, CreateOrderReviewRequest.class);
        assertTrue(validator.validate(create).isEmpty());
        assertEquals(List.of("clean"), create.tags());
        assertEquals(List.of("https://image.example/1"), create.photos());

        var invalidUpdate = json.readValue("""
                {"rating": 6, "comment": ""}
                """, UpdateOrderReviewRequest.class);
        assertEquals(2, validator.validate(invalidUpdate).size());
        var response = json.valueToTree(OrderReviewResponse.builder().rating(5).comment("Tốt")
                .verifiedPurchase(true).canEdit(true).canDelete(false).build());
        assertTrue(response.path("verifiedPurchase").asBoolean());
        assertTrue(response.path("canEdit").asBoolean());
        assertTrue(response.has("canDelete"));
        assertEquals(5, response.path("rating").asInt());
    }

    private UUID user() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users(id,email,password_hash,account_status) VALUES (?,?,'hash','ACTIVE')",
                id, id + "@example.test");
        return id;
    }

    private UUID withdrawal(UUID owner, UUID staff, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO wallet_withdrawals(id,user_id,amount,bank_code,bank_name,account_number,account_holder_name,
                                               status,accepted_by,dispute_deadline,created_at,updated_at,request_code)
                VALUES (?,?,100000,'TPB','TPBank','14200414210','NGUYEN VAN A',?,?,now()+interval '1 hour',now(),now(),?)
                """, id, owner, status, staff, "SLWD-" + id.toString().substring(0, 12));
        return id;
    }

    private MockMultipartFile image(String name, String contentType) {
        return new MockMultipartFile("file", name, contentType, new byte[]{1, 2, 3});
    }
}

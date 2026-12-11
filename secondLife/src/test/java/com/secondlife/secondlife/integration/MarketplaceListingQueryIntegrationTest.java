package com.secondlife.secondlife.integration;

import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.exception.ForbiddenException;
import com.secondlife.secondlife.service.IdentityAccessService;
import com.secondlife.secondlife.service.MarketplaceListingService;
import com.secondlife.secondlife.service.PostService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIf("databaseAvailable")
@SpringBootTest
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=update",
        "app.seeder.enabled=true", "app.catalog.seed-enabled=true",
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "spring.jpa.properties.hibernate.query.fail_on_pagination_over_collection_fetch=true"
})
class MarketplaceListingQueryIntegrationTest {
    private static final String DATABASE_ENV = "MARKETPLACE_QUERY_TEST_JDBC_URL";
    private static final GhnTestDatabase database = new GhnTestDatabase(DATABASE_ENV);

    static boolean databaseAvailable() { return GhnTestDatabase.available(DATABASE_ENV); }
    @AfterAll static void stopOwnContainer() { database.close(); }
    @DynamicPropertySource static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", database::getJdbcUrl);
        registry.add("spring.datasource.username", database::getUsername);
        registry.add("spring.datasource.password", database::getPassword);
    }

    @Autowired MarketplaceListingService service;
    @Autowired PostService postService;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired EntityManagerFactory entityManagerFactory;
    @MockitoBean IdentityAccessService identityAccess;
    @MockitoBean(name = "ollamaChatModel") ChatModel ollama;
    @MockitoBean(name = "googleGenAiChatModel") ChatModel google;

    private UUID sellerId;
    private UUID categoryId;
    private final List<UUID> activeIds = new ArrayList<>();

    @BeforeAll void startupDoesNotReadListingPages() {
        assertEquals(0, entityManagerFactory.unwrap(SessionFactory.class).getStatistics()
                .getEntityStatistics(com.secondlife.secondlife.entity.Post.class.getName()).getLoadCount());
    }

    @BeforeEach void listingsWithThreeImages() {
        activeIds.clear();
        sellerId = UUID.randomUUID();
        categoryId = UUID.randomUUID();
        jdbc.update("INSERT INTO users(id, email, password_hash) VALUES (?, ?, 'test-hash')",
                sellerId, sellerId + "@example.test");
        jdbc.update("INSERT INTO categories(id, name) VALUES (?, ?)", categoryId, "Query test " + categoryId);
        for (int index = 0; index < 9; index++) {
            UUID postId = UUID.randomUUID();
            if (index < 8) activeIds.add(postId);
            jdbc.update("""
                    INSERT INTO posts(id, user_id, category_id, title, status, created_at, published_at)
                    VALUES (?, ?, ?, ?, ?, now(), ?)
                    """, postId, sellerId, categoryId, "Product " + index, index < 8 ? "ACTIVE" : "DRAFT",
                    Timestamp.from(Instant.parse("2026-01-01T00:00:00Z").plusSeconds(index)));
            for (int image = 0; image < 3; image++) {
                jdbc.update("INSERT INTO post_images(post_id, image_position, image_url) VALUES (?, ?, ?)",
                        postId, image, imageUrl(postId, image));
            }
        }
        entityManagerFactory.unwrap(SessionFactory.class).getStatistics().clear();
    }

    @Test void pagedListingsLoadImagesWithBoundedQueriesAndKeepDatabasePagination() {
        var page = service.list(categoryId, null, PageRequest.of(1, 3, Sort.by("publishedAt").descending()));
        assertEquals(8, page.getTotalElements());
        assertEquals(1, page.getNumber());
        assertEquals(List.of(activeIds.get(4), activeIds.get(3), activeIds.get(2)),
                page.getContent().stream().map(listing -> listing.postId()).toList());
        for (var listing : page) {
            assertEquals(sellerId, listing.sellerId());
            assertEquals(List.of(imageUrl(listing.postId(), 0), imageUrl(listing.postId(), 1), imageUrl(listing.postId(), 2)),
                    listing.imageUrls());
        }
        long statements = entityManagerFactory.unwrap(SessionFactory.class).getStatistics().getPrepareStatementCount();
        assertEquals(4, statements, "Expected page, count, batched images and batched inspections");
    }

    @Test void pausingAndResumingPreservesPublicDetailAndInspectionDate() throws Exception {
        UUID postId = activeIds.getFirst();
        addInspection(postId, sellerId, "COMPLETED", "existing-seal", "A", 1);
        var initial = service.get(postId);
        when(identityAccess.hasAnyRole(sellerId, Set.of("SELLER", "ADMIN"))).thenReturn(true);

        assertThrows(ForbiddenException.class, () -> postService.setListingPaused(UUID.randomUUID(), postId, true));
        assertEquals("INACTIVE", postService.setListingPaused(sellerId, postId, true).status());
        assertEquals("INACTIVE", postService.setListingPaused(sellerId, postId, true).status());
        assertEquals(7, service.list(categoryId, null, PageRequest.of(0, 10)).getTotalElements());
        mvc.perform(get("/api/v1/posts/{postId}", postId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));
        assertNotNull(initial.inspectedAt());
        assertEquals(initial.inspectedAt(), service.get(postId).inspectedAt());

        assertEquals("ACTIVE", postService.setListingPaused(sellerId, postId, false).status());
        assertEquals(8, service.list(categoryId, null, PageRequest.of(0, 10)).getTotalElements());
        assertEquals(initial.inspectedAt(), service.get(postId).inspectedAt());
    }

    @Test void reservedOrInspectedListingWithWorkInProgressCannotBePaused() {
        UUID reserved = activeIds.get(0);
        UUID inspecting = activeIds.get(1);
        jdbc.update("UPDATE posts SET status = 'RESERVED' WHERE id = ?", reserved);
        addInspection(inspecting, sellerId, "INSPECTING", null, null, 1);

        assertThrows(ConflictException.class, () -> postService.setListingPaused(sellerId, reserved, true));
        assertThrows(ConflictException.class, () -> postService.setListingPaused(sellerId, inspecting, true));
        assertEquals("RESERVED", sellerPostStatus(reserved));
        assertEquals("ACTIVE", sellerPostStatus(inspecting));
    }

    @Test void pauseWaitsForAnOrderInTheTransactionThatLockedTheListing() throws Exception {
        UUID postId = activeIds.getFirst();
        UUID buyerId = UUID.randomUUID();
        jdbc.update("INSERT INTO users(id, email, password_hash) VALUES (?, ?, 'test-hash')",
                buyerId, buyerId + "@example.test");
        try (var worker = Executors.newSingleThreadExecutor()) {
            var started = new CountDownLatch(1);
            var pause = new TransactionTemplate(transactions).execute(transaction -> {
                jdbc.queryForObject("SELECT id FROM posts WHERE id = ? FOR UPDATE", UUID.class, postId);
                var pending = worker.submit(() -> {
                    started.countDown();
                    return postService.setListingPaused(sellerId, postId, true);
                });
                assertDoesNotThrow(() -> assertTrue(started.await(5, TimeUnit.SECONDS)));
                assertThrows(TimeoutException.class, () -> pending.get(300, TimeUnit.MILLISECONDS));
                jdbc.update("""
                        INSERT INTO orders(id, post_id, buyer_id, seller_id, final_price,
                                           status, escrow_status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, 100000, 'PROCESSING', 'HELD', now(), now())
                        """, UUID.randomUUID(), postId, buyerId, sellerId);
                return pending;
            });
            var failure = assertThrows(ExecutionException.class, () -> pause.get(5, TimeUnit.SECONDS));
            assertInstanceOf(ConflictException.class, failure.getCause());
            assertEquals("Sản phẩm đang có đơn hàng chưa hoàn tất", failure.getCause().getMessage());
        }
        assertEquals("ACTIVE", sellerPostStatus(postId));
    }

    @Test void listingDetailLoadsImagesInspectionAndReturnStatusInThreeQueries() {
        var listing = service.get(activeIds.getFirst());
        assertEquals(List.of(imageUrl(listing.postId(), 0), imageUrl(listing.postId(), 1), imageUrl(listing.postId(), 2)),
                listing.imageUrls());
        assertEquals(3, entityManagerFactory.unwrap(SessionFactory.class).getStatistics().getPrepareStatementCount());
    }

    @Test
    void publicEndpointsUseInspectionVerdictsAndExcludeUnsettledCancellations() throws Exception {
        UUID buyerId = UUID.randomUUID();
        jdbc.update("INSERT INTO users(id, email, password_hash) VALUES (?, ?, 'test-hash')",
                buyerId, buyerId + "@example.test");

        UUID failedPost = activeIds.get(0);
        addInspection(failedPost, buyerId, "COMPLETED", "old-seal", "B", 1);
        addInspection(failedPost, buyerId, "PASSED", null, "A", 2);
        addInspection(failedPost, buyerId, "FAILED", "failed-seal", "FAILED-GRADE", 3);
        addInspection(activeIds.get(1), buyerId, "COMPLETED", "public-seal", "A", 1);
        UUID returned = addInspection(activeIds.get(2), buyerId, "CANCELLED", null, "B", 1);
        recordSettlement(returned, "PASSED_BUYER_DEFAULTED", true);
        UUID pending = addInspection(activeIds.get(3), buyerId, "CANCELLED", null, "C", 1);
        recordSettlement(pending, "PASSED_BUYER_DEFAULTED", false);
        UUID expired = addInspection(activeIds.get(4), buyerId, "CANCELLED", null, "D", 1);
        recordSettlement(expired, "CANCELLED_BEFORE_INSPECTION", false);
        addInspection(activeIds.get(5), buyerId, "FAILED", "failed-only-seal", "Fair", 1);
        UUID passedPost = activeIds.get(6);
        addInspection(passedPost, buyerId, "FAILED", "old-failed-seal", "C", 1);
        addInspection(passedPost, buyerId, "PASSED", null, "A", 2);
        addInspection(activeIds.get(7), buyerId, "INSPECTING", "issued-seal", "A", 1);

        mvc.perform(get("/api/v1/posts").param("categoryId", categoryId.toString()).param("size", "8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(8))
                .andExpect(jsonPath("$.data.content[7].isInspected").value(false))
                .andExpect(jsonPath("$.data.content[7].conditionGrade").value(nullValue()))
                .andExpect(jsonPath("$.data.content[7].tamperSealId").value(nullValue()))
                .andExpect(jsonPath("$.data.content[6].isInspected").value(true))
                .andExpect(jsonPath("$.data.content[6].tamperSealId").value("public-seal"))
                .andExpect(jsonPath("$.data.content[5].isInspected").value(true))
                .andExpect(jsonPath("$.data.content[5].conditionGrade").value("B"))
                .andExpect(jsonPath("$.data.content[4].isInspected").value(false))
                .andExpect(jsonPath("$.data.content[4].conditionGrade").value(nullValue()))
                .andExpect(jsonPath("$.data.content[3].isInspected").value(false))
                .andExpect(jsonPath("$.data.content[2].isInspected").value(false))
                .andExpect(jsonPath("$.data.content[1].isInspected").value(true))
                .andExpect(jsonPath("$.data.content[0].isInspected").value(false));
        mvc.perform(get("/api/v1/posts/search").param("categoryId", categoryId.toString())
                        .param("inspected", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.content[0].postId").value(passedPost.toString()))
                .andExpect(jsonPath("$.data.content[0].isInspected").value(true));
        mvc.perform(get("/api/v1/posts/{postId}", failedPost))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isInspected").value(false))
                .andExpect(jsonPath("$.data.tamperSealId").value(nullValue()))
                .andExpect(jsonPath("$.data.inspectionMethod").value(nullValue()));
        mvc.perform(get("/api/v1/posts/{postId}", passedPost))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isInspected").value(true))
                .andExpect(jsonPath("$.data.conditionGrade").value("A"))
                .andExpect(jsonPath("$.data.inspectionMethod").value("AT_CENTER"));
    }

    @Test
    void passedHomeInspectionRemainsPublicAfterBuyerDoesNotContinue() throws Exception {
        UUID buyerId = UUID.randomUUID();
        jdbc.update("INSERT INTO users(id, email, password_hash) VALUES (?, ?, 'test-hash')",
                buyerId, buyerId + "@example.test");

        UUID returnedToSale = activeIds.getFirst();
        UUID laterFailed = activeIds.get(1);
        UUID cancelledBeforeInspection = activeIds.get(2);
        UUID pendingHubReturn = activeIds.get(3);
        UUID homePass = addInspection(returnedToSale, buyerId, "CANCELLED", null, "Good", 1);
        UUID olderHomePass = addInspection(laterFailed, buyerId, "CANCELLED", null, "Good", 1);
        UUID homeCancellation = addInspection(cancelledBeforeInspection, buyerId, "CANCELLED", null, null, 1);
        UUID recentFailure = addInspection(laterFailed, buyerId, "FAILED", null, "Fair", 2);
        jdbc.update("UPDATE inspection_orders SET order_type = 'AT_HOME' WHERE id IN (?, ?, ?, ?)",
                homePass, olderHomePass, homeCancellation, recentFailure);
        recordSettlement(homePass, "PASSED_BUYER_DEFAULTED", false);
        recordSettlement(olderHomePass, "PASSED_BUYER_DEFAULTED", false);
        recordSettlement(homeCancellation, "CANCELLED_BEFORE_INSPECTION", false);
        recordSettlement(addInspection(pendingHubReturn, buyerId, "CANCELLED", null, "A", 1),
                "PASSED_BUYER_DEFAULTED", false);

        mvc.perform(get("/api/v1/posts").param("categoryId", categoryId.toString()).param("size", "8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[7].postId").value(returnedToSale.toString()))
                .andExpect(jsonPath("$.data.content[7].isInspected").value(true))
                .andExpect(jsonPath("$.data.content[7].inspectionMethod").value("AT_HOME"))
                .andExpect(jsonPath("$.data.content[6].isInspected").value(false))
                .andExpect(jsonPath("$.data.content[5].isInspected").value(false))
                .andExpect(jsonPath("$.data.content[4].isInspected").value(false));
        mvc.perform(get("/api/v1/posts/search").param("categoryId", categoryId.toString())
                        .param("inspected", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].postId").value(returnedToSale.toString()))
                .andExpect(jsonPath("$.data.content[0].inspectionMethod").value("AT_HOME"));
        mvc.perform(get("/api/v1/posts/{postId}", returnedToSale))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isInspected").value(true))
                .andExpect(jsonPath("$.data.inspectionMethod").value("AT_HOME"))
                .andExpect(jsonPath("$.data.conditionGrade").value("Good"));
    }

    @Test void marketplaceSearchCombinesFiltersBeforeSortingAndPaging() throws Exception {
        jdbc.update("INSERT INTO user_profiles (id, user_id, full_name, province) VALUES (?, ?, 'Seller', 'Hà Nội')",
                UUID.randomUUID(), sellerId);
        String warehouse = "Kho Dịch vụ, Đà Nẵng, Việt Nam";
        jdbc.update("INSERT INTO shipping_pickup_addresses (user_id, address_json) VALUES (?, ?)",
                sellerId, "{\"address\":\"" + warehouse + "\"}");
        mvc.perform(get("/api/v1/posts/{postId}", activeIds.getFirst()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sellerAddress").value(warehouse));
        mvc.perform(get("/api/v1/posts/search").param("categoryId", categoryId.toString()).param("location", "Hà Nội"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
        jdbc.update("UPDATE posts SET title = ?, brand = ?, description = ?, item_condition = ?, price = ? WHERE id = ?",
                "Máy giặt cửa trước", "LG", "Động cơ inverter", "USED_GOOD", 3000000, activeIds.get(0));
        jdbc.update("UPDATE posts SET title = ?, description = ?, item_condition = ?, price = ? WHERE id = ?",
                "Máy giặt LG", "Động cơ inverter", "GOOD", 2500000, activeIds.get(1));
        jdbc.update("UPDATE posts SET title = ?, brand = ?, description = ?, item_condition = ?, price = ? WHERE id = ?",
                "Máy giặt", "Samsung", "Động cơ inverter, tương đương LG", "USED_GOOD", 2500000, activeIds.get(2));
        jdbc.update("UPDATE posts SET title = ?, description = ?, item_condition = ?, price = ? WHERE id = ?",
                "Máy giặt LGX", "Động cơ inverter", "USED_GOOD", 2500000, activeIds.get(3));
        jdbc.update("UPDATE posts SET title = ?, brand = ?, description = ?, item_condition = ?, price = ? WHERE id = ?",
                "Máy giặt", "LG", "Động cơ inverter", "LIKE_NEW", 2000000, activeIds.get(4));

        var filters = get("/api/v1/posts/search").param("categoryId", categoryId.toString())
                .param("q", " inverter ").param("brand", "lg").param("condition", "USED_GOOD")
                .param("minPrice", "2500000").param("maxPrice", "3000000")
                .param("location", "đà nẵng").param("sort", "priceAsc").param("size", "1");
        mvc.perform(filters)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.content[0].postId").value(activeIds.get(1).toString()));
        mvc.perform(filters.param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].postId").value(activeIds.get(0).toString()))
                .andExpect(jsonPath("$.data.content[0].brand").value("LG"));
        mvc.perform(get("/api/v1/posts/search").param("categoryId", categoryId.toString())
                        .param("q", "_").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
        mvc.perform(get("/api/v1/posts/search").param("minPrice", "100").param("maxPrice", "90"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void activePostIsPublishedAgainWhenItsHubReturnIsDelivered() {
        UUID buyerId = UUID.randomUUID();
        jdbc.update("INSERT INTO users(id, email, password_hash) VALUES (?, ?, 'test-hash')",
                buyerId, buyerId + "@example.test");
        UUID postId = activeIds.getFirst();
        UUID inspectionId = addInspection(postId, buyerId, "CANCELLED", null, "B", 1);
        recordSettlement(inspectionId, "PASSED_BUYER_DEFAULTED", false);
        addShipment(inspectionId, buyerId, "SELLER_TO_CENTER", "DELIVERED");

        assertEquals(7, service.list(categoryId, null, PageRequest.of(0, 10)).getTotalElements());
        assertEquals("RETURNING", service.get(postId).status());
        assertEquals("RETURNING", postService.getMyPostDetail(sellerId, postId).status());
        assertEquals("RETURNING", sellerPostStatus(postId));

        addShipment(inspectionId, buyerId, "CENTER_TO_SELLER", "PICKED");
        assertEquals(7, service.list(categoryId, null, PageRequest.of(0, 10)).getTotalElements());

        jdbc.update("UPDATE shipments SET status = 'DELIVERED' WHERE inspection_order_id = ? AND leg = 'CENTER_TO_SELLER'",
                inspectionId);
        assertEquals(8, service.list(categoryId, null, PageRequest.of(0, 10)).getTotalElements());
        assertEquals("ACTIVE", service.get(postId).status());
        assertEquals("ACTIVE", sellerPostStatus(postId));
    }

    private String sellerPostStatus(UUID postId) {
        return postService.getMyPosts(sellerId, PageRequest.of(0, 20)).getContent().stream()
                .filter(post -> post.id().equals(postId)).findFirst().orElseThrow().status();
    }

    private void addShipment(UUID inspectionId, UUID buyerId, String leg, String status) {
        jdbc.update("""
                INSERT INTO shipments(id, inspection_order_id, seller_id, buyer_id, leg, request_id,
                                      client_order_code, status, payload, created_at, updated_at)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, gen_random_uuid(), ?, ?, '{}', now(), now())
                """, inspectionId, sellerId, buyerId, leg, UUID.randomUUID().toString(), status);
    }

    private UUID addInspection(UUID postId, UUID buyerId, String status, String seal, String grade, long sequence) {
        UUID inspectionId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO inspection_orders (id, post_id, seller_id, buyer_id, inspection_scope, status,
                                               tamper_seal_id, condition_grade, created_at, inspection_fee, shipping_fee)
                VALUES (?, ?, ?, ?, 'BUYER_REQUEST', ?, ?, ?, ?, 100000, 30000)
                """, inspectionId, postId, sellerId, buyerId, status, seal, grade,
                Timestamp.from(Instant.parse("2026-01-02T00:00:00Z").plusSeconds(sequence)));
        return inspectionId;
    }

    private void recordSettlement(UUID inspectionId, String outcome, boolean returnSettled) {
        Timestamp settledAt = returnSettled ? Timestamp.from(Instant.now()) : null;
        jdbc.update("""
                INSERT INTO inspection_fee_settlements
                    (inspection_order_id, outcome, total_collected, return_shipping_settled_at)
                VALUES (?, ?, 0, ?)
                """, inspectionId, outcome, settledAt);
    }

    private String imageUrl(UUID postId, int position) {
        return "https://example.test/" + postId + "/" + position + ".jpg";
    }
}

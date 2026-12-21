package com.secondlife.secondlife.integration;

import com.secondlife.secondlife.dto.response.AdminOrderResponse;
import com.secondlife.secondlife.entity.SellerVerification;
import com.secondlife.secondlife.entity.SellerVerificationEvent;
import com.secondlife.secondlife.enums.AccountStatus;
import com.secondlife.secondlife.enums.EscrowStatus;
import com.secondlife.secondlife.enums.OrderStatus;
import com.secondlife.secondlife.enums.SellerVerificationStatus;
import com.secondlife.secondlife.enums.VerificationEventType;
import com.secondlife.secondlife.enums.VerificationType;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.repository.SellerVerificationEventRepository;
import com.secondlife.secondlife.repository.SellerVerificationRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.AdminOrderService;
import com.secondlife.secondlife.service.ChatService;
import com.secondlife.secondlife.service.CreditPurchaseService;
import com.secondlife.secondlife.service.InspectionChecklistService;
import com.secondlife.secondlife.service.InspectionService;
import com.secondlife.secondlife.service.MarketplaceListingService;
import com.secondlife.secondlife.service.NegotiationService;
import com.secondlife.secondlife.service.OrderService;
import com.secondlife.secondlife.service.OrderFeedService;
import com.secondlife.secondlife.service.SellerReputationService;
import com.secondlife.secondlife.service.SellerVerificationService;
import com.secondlife.secondlife.service.UserService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIf("databaseAvailable")
@SpringBootTest
@TestPropertySource(locations = "classpath:application-test.properties", properties = {
        "spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=none", "app.seeder.enabled=false",
        "spring.jpa.properties.hibernate.generate_statistics=true", "spring.jpa.open-in-view=false",
        "spring.jpa.properties.hibernate.query.fail_on_pagination_over_collection_fetch=true"
})
class ReadQueryIntegrationTest {
    private static final String DATABASE_ENV = "READ_QUERY_TEST_JDBC_URL";
    private static final GhnTestDatabase database = new GhnTestDatabase(DATABASE_ENV);

    static boolean databaseAvailable() {
        return GhnTestDatabase.available(DATABASE_ENV);
    }

    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", database::getJdbcUrl);
        properties.add("spring.datasource.username", database::getUsername);
        properties.add("spring.datasource.password", database::getPassword);
    }

    @AfterAll static void closeDatabase() {
        database.close();
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManagerFactory factory;
    @Autowired PlatformTransactionManager transactions;
    @Autowired ChatService chats;
    @Autowired CreditPurchaseService credits;
    @Autowired OrderService orders;
    @Autowired AdminOrderService adminOrders;
    @Autowired OrderFeedService orderFeed;
    @Autowired NegotiationService negotiations;
    @Autowired MarketplaceListingService marketplace;
    @Autowired InspectionService inspections;
    @Autowired InspectionChecklistService checklists;
    @Autowired UserService users;
    @Autowired SellerVerificationService verifications;
    @Autowired SellerReputationService reputation;
    @Autowired SellerVerificationRepository verificationRepository;
    @Autowired SellerVerificationEventRepository events;
    @Autowired UserRepository userRepository;

    private UUID buyer;
    private UUID category;
    private String prefix;
    private Statistics statistics;

    @BeforeEach void fixture() {
        prefix = "read-" + UUID.randomUUID();
        buyer = user("Buyer");
        category = UUID.randomUUID();
        jdbc.update("INSERT INTO categories(id,name) VALUES (?,?)", category, prefix);
        statistics = factory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
    }

    @AfterEach void reportQueries(TestInfo test) {
        System.out.println("READ_QUERY " + test.getTestMethod().orElseThrow().getName() + "=" + statistics.getPrepareStatementCount());
    }

    @Test void roomsKeepOrderLatestMessageAndEmptyRoomFallbackWithBoundedQueries() {
        List<UUID> roomIds = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            UUID seller = user("Seller " + i);
            UUID post = post(seller, i);
            String postStatus = List.of("ACTIVE", "RESERVED", "SOLD", "PAYMENT_PENDING", "REJECTED", "PENDING").get(i);
            jdbc.update("UPDATE posts SET status=?,price=?,image_url=? WHERE id=?", postStatus,
                    new BigDecimal(1000 + i), i == 5 ? null : "https://image/" + i + "/primary", post);
            UUID room = UUID.randomUUID();
            roomIds.addFirst(room);
            jdbc.update("INSERT INTO chat_rooms(room_id,post_id,buyer_id,seller_id,created_at,updated_at) VALUES (?,?,?,?,?,?)",
                    room, post, buyer, seller, time(0), time(i));
            if (i != 5) {
                message(room, seller, "old " + i, 1);
                message(room, seller, "latest " + i, 2);
            }
        }
        assertTrue(chats.getUserRooms(user("Outsider")).isEmpty());
        statistics.clear();
        var result = chats.getUserRooms(buyer);
        assertEquals(roomIds, result.stream().map(r -> r.id()).toList());
        assertEquals("New Conversation", result.getFirst().lastMessage());
        assertEquals("latest 4", result.get(1).lastMessage());
        assertEquals("Seller 4", result.get(1).sellerName());
        assertEquals("latest 0", result.getLast().lastMessage());
        for (int i = 0; i < 6; i++) {
            var room = result.get(5 - i);
            assertEquals(new BigDecimal(1000 + i).setScale(2), room.postPrice());
            assertEquals(List.of("ACTIVE", "RESERVED", "SOLD", "PAYMENT_PENDING", "REJECTED", "PENDING").get(i), room.postStatus());
            assertEquals(i == 5 ? null : "https://image/" + i + "/primary", room.postImageUrl());
        }
        boundedQueries(2);
    }

    @Test void creditHistoryKeepsMissingIntentAndPageOrderWithBoundedQueries() {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 6; i++) ids.add(purchase(buyer, i));
        purchase(user("Other"), 100);
        statistics.clear();
        var result = credits.getPurchases(buyer, PageRequest.of(0, 5));
        assertEquals(6, result.totalElements());
        assertEquals(List.of(ids.get(5), ids.get(4), ids.get(3), ids.get(2), ids.get(1)),
                result.items().stream().map(p -> p.id()).toList());
        assertEquals(new BigDecimal("1000.00"), result.items().getFirst().snapshot().finalFee());
        boundedQueries(3);
    }

    @Test void buyerOrdersKeepWalletAndBankPaymentDetailsWithBoundedQueries() {
        UUID seller = user("Seller");
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 6; i++) ids.add(order(seller, i, i != 4));
        UUID postId = jdbc.queryForObject("SELECT post_id FROM orders WHERE id=?", UUID.class, ids.getLast());
        UUID negotiationId = negotiation(postId, buyer, 5);
        jdbc.update("UPDATE orders SET negotiation_id=? WHERE id=?", negotiationId, ids.getLast());
        jdbc.update("UPDATE deposit_requests SET received_amount=200 WHERE order_id=?", ids.get(3));
        jdbc.update("UPDATE deposit_requests SET expires_at=? WHERE order_id=?", time(0), ids.get(2));
        statistics.clear();
        var result = orders.getBuyerOrders(buyer, PageRequest.of(0, 5, Sort.by("createdAt").descending()));
        assertEquals(6, result.getTotalElements());
        assertEquals(List.of(ids.get(5), ids.get(4), ids.get(3), ids.get(2), ids.get(1)),
                result.map(o -> o.id()).getContent());
        var latest = result.getContent().getFirst();
        assertEquals(buyer, latest.buyerId());
        assertEquals(seller, latest.sellerId());
        assertEquals(negotiationId, latest.negotiationId());
        assertNotNull(latest.payment());
        assertEquals("PENDING", latest.payment().status());
        assertNull(result.getContent().get(1).payment());
        assertEquals("PARTIALLY_PAID", result.getContent().get(2).payment().status());
        assertEquals(new BigDecimal("800.00"), result.getContent().get(2).payment().remainingAmount());
        assertEquals("EXPIRED", result.getContent().get(3).payment().status());
        assertEquals(BigDecimal.ZERO, result.getContent().get(3).payment().remainingAmount());
        assertEquals("Post 5", result.getContent().getFirst().postTitle());
        assertEquals(new BigDecimal("1000.00"), result.getContent().getFirst().totalAmount());
        boundedQueries(3);
    }

    @Test void sellerOrdersKeepPageAndBankDetailsWithBoundedQueries() {
        UUID seller = user("Seller");
        for (int i = 0; i < 6; i++) order(seller, i, true);
        statistics.clear();
        var result = orders.getSellerOrders(seller, PageRequest.of(1, 3, Sort.by("createdAt").descending()));
        assertEquals(6, result.getTotalElements());
        assertEquals(List.of("Post 2", "Post 1", "Post 0"), result.map(o -> o.postTitle()).getContent());
        assertTrue(result.stream().allMatch(o -> o.payment() != null));
        boundedQueries(3);
    }

    @Test void adminOrdersFilterBeforePagingAndLoadLinkedInspectionsAndPhotosInBulk() {
        UUID seller = user("Seller without profile");
        jdbc.update("DELETE FROM user_profiles WHERE user_id=?", seller);
        String sellerEmail = prefix + seller + "@example.test";
        UUID oldest = order(seller, 0, false);
        UUID recent = order(seller, 1, false);
        UUID direct = order(seller, 2, false);
        linkedInspection(oldest, "CANCELLED", 0);
        linkedInspection(recent, "CANCELLED", 0);
        UUID latestInspection = linkedInspection(recent, "PASSED", 1);

        statistics.clear();
        var inspected = adminOrders.getAdminOrders(OrderStatus.PROCESSING, EscrowStatus.HELD, sellerEmail,
                true, PageRequest.of(0, 1));
        assertEquals(2, inspected.getTotalElements());
        assertEquals(2, inspected.getTotalPages());
        var first = inspected.getContent().getFirst();
        assertEquals(recent, first.id());
        assertEquals(latestInspection, first.inspectionOrderId());
        assertEquals("PASSED", first.inspectionStatus());
        assertTrue(first.hasInspection());
        assertEquals("https://image/1/0", first.postImageUrl());
        assertEquals("Buyer", first.buyerName());
        assertEquals(sellerEmail, first.sellerName());
        boundedQueries(4);

        var nextPage = adminOrders.getAdminOrders(null, null, sellerEmail, true, PageRequest.of(1, 1));
        assertEquals(2, nextPage.getTotalElements());
        assertEquals(oldest, nextPage.getContent().getFirst().id());

        var directOnly = adminOrders.getAdminOrders(null, null, sellerEmail, false, PageRequest.of(0, 1));
        assertEquals(1, directOnly.getTotalElements());
        assertEquals(direct, directOnly.getContent().getFirst().id());
        assertFalse(directOnly.getContent().getFirst().hasInspection());

        statistics.clear();
        var all = adminOrders.getAdminOrders(null, null, sellerEmail, null, PageRequest.of(0, 3));
        assertEquals(List.of(direct, recent, oldest), all.map(AdminOrderResponse::id).getContent());
        boundedQueries(4);

        var detail = adminOrders.getAdminOrderById(recent);
        assertEquals(latestInspection, detail.inspectionOrderId());

        var byOrderId = adminOrders.getAdminOrders(null, null, "#" + recent.toString(),
                null, PageRequest.of(0, 1));
        assertEquals(1, byOrderId.getTotalElements());
        assertEquals(recent, byOrderId.getContent().getFirst().id());

        statistics.clear();
        var beyondLastPage = adminOrders.getAdminOrders(null, null, sellerEmail, true, PageRequest.of(3, 1));
        assertTrue(beyondLastPage.isEmpty());
        assertEquals(2, beyondLastPage.getTotalElements());
        assertEquals(3, beyondLastPage.getNumber());
        boundedQueries(2);
    }

    @Test void missingBankPaymentStillReturnsNotFound() {
        UUID order = order(user("Seller"), 0, true);
        jdbc.update("DELETE FROM deposit_requests WHERE order_id=?", order);
        assertThrows(NotFoundException.class,
                () -> orders.getBuyerOrders(buyer, PageRequest.of(0, 5)));
    }

    @Test void orderFeedFiltersBeforePaginationAndKeepsLinkedInspectionsOnOneRow() {
        UUID seller = user("Nguyễn Văn An");
        UUID linkedOrder = order(seller, 0, false);
        UUID directOrder = order(seller, 1, false);
        jdbc.update("UPDATE orders SET status='SHIPPED' WHERE id=?", linkedOrder);
        UUID linkedInspection = UUID.randomUUID();
        UUID standaloneInspection = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO inspection_orders(id,post_id,buyer_id,seller_id,order_id,status,inspection_fee,shipping_fee,created_at,updated_at)
                SELECT ?,post_id,buyer_id,seller_id,id,'DELIVERING_TO_BUYER',0,0,?,? FROM orders WHERE id=?
                """, linkedInspection, time(0), time(0), linkedOrder);
        jdbc.update("""
                INSERT INTO inspection_orders(id,post_id,buyer_id,seller_id,status,inspection_fee,shipping_fee,created_at,updated_at)
                VALUES (?,?,?,?,'INSPECTING',0,0,?,?)
                """, standaloneInspection, post(seller, 2), buyer, seller, time(2), time(2));

        var page = orderFeed.read(buyer, "buyer", "all", "nguyễn văn an", 1, 1, null);
        assertEquals(3, page.totalElements());
        assertEquals(3, page.totalPages());
        assertEquals(directOrder, page.items().getFirst().order().id());
        assertEquals(2L, page.counts().get("with_inspection"));
        assertEquals(1L, page.counts().get("inspecting"));

        var pickup = orderFeed.read(buyer, "buyer", "awaiting_pickup", "Post 1", 0, 10, null);
        assertEquals(1, pickup.totalElements());
        assertEquals(directOrder, pickup.items().getFirst().order().id());
        assertNull(pickup.items().getFirst().inspection());

        statistics.clear();
        var shipping = orderFeed.read(buyer, "buyer", "shipping", "Post 0", 0, 10, standaloneInspection);
        assertEquals(1, shipping.totalElements());
        assertEquals(linkedOrder, shipping.items().getFirst().order().id());
        assertEquals(linkedInspection, shipping.items().getFirst().inspection().id());
        assertEquals(standaloneInspection, shipping.detail().inspection().id());
        assertEquals("Nguyễn Văn An", shipping.items().getFirst().sellerName());
        assertEquals(category, shipping.items().getFirst().categoryId());
        assertEquals(List.of("https://image/0/0", "https://image/0/1"),
                shipping.items().getFirst().inspection().postImageUrls());
        boundedQueries(4);

        var unrelated = orderFeed.read(user("Other"), "all", "all", "", 0, 10, linkedInspection);
        assertEquals(0, unrelated.totalElements());
        assertNull(unrelated.detail());
        assertEquals(0, orderFeed.read(seller, "buyer", "all", "", 0, 10, null).totalElements());
    }

    @Test void orderFeedSeparatesPreListingInspectionsFromPurchaseCountsAndPages() {
        UUID seller = user("Seller");
        UUID purchase = order(seller, 0, false);
        UUID buyerInspection = UUID.randomUUID();
        UUID preListingPending = UUID.randomUUID();
        UUID preListingCompleted = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO inspection_orders
                (id,post_id,buyer_id,seller_id,status,inspection_scope,inspection_fee,shipping_fee,created_at)
                VALUES (?,?,?,?,'INSPECTING','BUYER_REQUEST',0,0,?),
                       (?,?,null,?,'PENDING','PRE_LISTING',0,0,?),
                       (?,?,null,?,'COMPLETED','PRE_LISTING',0,0,?)
                """, buyerInspection, post(seller, 1), buyer, seller, time(1),
                preListingPending, post(seller, 2), seller, time(2),
                preListingCompleted, post(seller, 3), seller, time(3));

        var all = orderFeed.read(seller, "seller", "all", "", 1, 1, null);
        assertEquals(2, all.totalElements());
        assertEquals(purchase, all.items().getFirst().order().id());
        assertEquals(1L, all.counts().get("inspecting"));
        assertEquals(1L, all.counts().get("with_inspection"));
        assertEquals(0L, all.counts().get("completed"));
        assertEquals(2L, all.counts().get("pre_listing"));

        var preListing = orderFeed.read(seller, "seller", "pre_listing", "", 1, 1, preListingCompleted);
        assertEquals(2, preListing.totalElements());
        assertEquals(2, preListing.totalPages());
        assertNull(preListing.items().getFirst().order());
        assertEquals(preListingPending, preListing.items().getFirst().inspection().id());
        assertEquals(preListingCompleted, preListing.detail().inspection().id());

        var purchaseInspections = orderFeed.read(seller, "all", "with_inspection", "", 0, 10, null);
        assertEquals(1, purchaseInspections.totalElements());
        assertEquals(buyerInspection, purchaseInspections.items().getFirst().inspection().id());
        assertEquals(0, orderFeed.read(buyer, "all", "pre_listing", "", 0, 10, null).totalElements());
    }

    @Test void marketplaceKeepsDatabasePaginationImagesAndSellerProfilesWithBoundedQueries() {
        for (int i = 0; i < 6; i++) post(user("Seller " + i), i);
        jdbc.update("UPDATE posts SET status='DRAFT' WHERE category_id=? AND title='Post 0'", category);
        statistics.clear();
        var result = marketplace.list(category, null, PageRequest.of(0, 3, Sort.by("publishedAt").descending()));
        assertEquals(5, result.getTotalElements());
        assertEquals(List.of("Seller 5", "Seller 4", "Seller 3"), result.map(p -> p.sellerName()).getContent());
        assertEquals(List.of("https://image/5/0", "https://image/5/1"), result.getContent().getFirst().imageUrls());
        boundedQueries(3);
    }

    @Test void inspectionPagesKeepNamesImagesAndUnassignedInspectorWithBoundedQueries() {
        for (int i = 0; i < 6; i++) {
            UUID seller = user("Seller " + i);
            jdbc.update("INSERT INTO inspection_orders(id,post_id,buyer_id,seller_id,status,inspection_fee,shipping_fee,created_at) VALUES (?,?,?,?,'PENDING',0,0,?)",
                    UUID.randomUUID(), post(seller, i), buyer, seller, time(i));
        }
        statistics.clear();
        var result = inspections.getBuyerOrders(buyer, PageRequest.of(0, 3));
        assertEquals(6, result.getTotalElements());
        assertEquals(List.of("Seller 5", "Seller 4", "Seller 3"), result.map(o -> o.sellerName()).getContent());
        assertNull(result.getContent().getFirst().inspectorId());
        assertEquals("Buyer", result.getContent().getFirst().buyerName());
        assertEquals(List.of("https://image/5/0", "https://image/5/1"), result.getContent().getFirst().postImageUrls());
        boundedQueries(3);
    }

    @Test void adminUserPagesKeepRolesProfilesAndFilteringWithBoundedQueries() {
        for (int i = 0; i < 6; i++) {
            UUID user = user("Member " + i);
            jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE code='BUYER'", user);
        }
        statistics.clear();
        var result = users.getAdminUsers(prefix, AccountStatus.ACTIVE, "BUYER",
                PageRequest.of(0, 3, Sort.by("email")));
        assertEquals(6, result.totalElements());
        assertTrue(result.items().stream().allMatch(u -> u.fullName().startsWith("Member ")));
        assertTrue(result.items().stream().allMatch(u -> u.roles().equals(Set.of("BUYER"))));
        boundedQueries(3);
    }

    @Test void adminUsersWithoutProfilesAndRolesRemainVisible() {
        String email = prefix + "-no-profile@example.test";
        jdbc.update("INSERT INTO users(id,email,password_hash,account_status) VALUES (?,?,'hash','ACTIVE')",
                UUID.randomUUID(), email);
        statistics.clear();
        var result = users.getAdminUsers(email, null, null, PageRequest.of(0, 5));
        assertEquals(1, result.totalElements());
        assertNull(result.items().getFirst().fullName());
        assertTrue(result.items().getFirst().roles().isEmpty());
        boundedQueries(3);
    }

    @Test void adminUsersExcludeDeletedAccountsByDefault() {
        String activeEmail = prefix + "-active@example.test";
        String deletedEmail = prefix + "-deleted@example.test";
        jdbc.update("INSERT INTO users(id,email,password_hash,account_status) VALUES (?,?,'hash','ACTIVE')",
                UUID.randomUUID(), activeEmail);
        jdbc.update("INSERT INTO users(id,email,password_hash,account_status) VALUES (?,?,'hash','DELETED')",
                UUID.randomUUID(), deletedEmail);

        var defaultList = users.getAdminUsers(prefix, null, null, PageRequest.of(0, 20));
        assertTrue(defaultList.items().stream().anyMatch(u -> activeEmail.equals(u.email())));
        assertTrue(defaultList.items().stream().noneMatch(u -> deletedEmail.equals(u.email())));

        var deletedOnly = users.getAdminUsers(prefix, AccountStatus.DELETED, null, PageRequest.of(0, 20));
        assertEquals(1, deletedOnly.totalElements());
        assertEquals(deletedEmail, deletedOnly.items().getFirst().email());
    }

    @Test void checklistListKeepsItemOrderingAndEmptyTemplatesWithBoundedQueries() {
        for (int i = 0; i < 5; i++) {
            UUID template = UUID.randomUUID();
            jdbc.update("INSERT INTO inspection_checklist_templates(id,category_id,title,is_active) VALUES (?,?,?,true)",
                    template, category, prefix + i);
            if (i != 0) for (int j = 2; j >= 1; j--) {
                jdbc.update("INSERT INTO inspection_checklist_items(id,template_id,item_title,order_index,is_mandatory) VALUES (?,?,?,?,true)",
                        UUID.randomUUID(), template, "Item " + j, j);
            }
        }
        statistics.clear();
        var result = checklists.getAllTemplates().stream().filter(t -> t.title().startsWith(prefix)).toList();
        assertEquals(5, result.size());
        assertTrue(result.stream().allMatch(t -> prefix.equals(t.categoryName())));
        assertEquals(1, result.stream().filter(t -> t.items().isEmpty()).count());
        for (var template : result) if (!template.items().isEmpty()) {
            assertEquals(List.of("Item 1", "Item 2"), template.items().stream().map(i -> i.itemTitle()).toList());
        }
        boundedQueries(1);
    }

    @Test void verificationHistoryKeepsEventOrderAndDoesNotMixApplicationsWithBoundedQueries() {
        List<UUID> ids = new TransactionTemplate(transactions).execute(status -> {
            var user = userRepository.findById(buyer).orElseThrow();
            List<UUID> created = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                var application = new SellerVerification();
                application.setUser(user);
                application.setVerificationType(VerificationType.CITIZEN_ID);
                application.setDocumentFrontUrl("front");
                application.setDocumentBackUrl("back");
                application.setStatus(SellerVerificationStatus.REJECTED);
                verificationRepository.saveAndFlush(application);
                created.addFirst(application.getId());
                events.saveAndFlush(new SellerVerificationEvent(application, VerificationEventType.SUBMITTED,
                        null, SellerVerificationStatus.SUBMITTED, null, "USER", null, "submitted " + i));
                events.saveAndFlush(new SellerVerificationEvent(application, VerificationEventType.EKYC_STARTED,
                        SellerVerificationStatus.SUBMITTED, SellerVerificationStatus.EKYC_PENDING, null, "SYSTEM", null, "started " + i));
            }
            return created;
        });
        jdbc.update("""
                INSERT INTO seller_onboarding(user_id,shop_name,email,phone,pickup_address_json,created_at,updated_at)
                VALUES (?,'Read Shop','shop@example.test','0901234567',?,now(),now())
                """, buyer, "{\"name\":\"Shop\",\"phone\":\"0901234567\",\"address\":\"  12 Street  \" ,\"latitude\":10,\"longitude\":106}");
        statistics.clear();
        var result = verifications.getVerificationHistory(buyer);
        assertEquals(ids, result.stream().map(v -> v.id()).toList());
        assertEquals(List.of("submitted 4", "started 4"), result.getFirst().eventHistory().stream().map(e -> e.notes()).toList());
        assertEquals(List.of("submitted 0", "started 0"), result.getLast().eventHistory().stream().map(e -> e.notes()).toList());
        assertEquals("Buyer", result.getFirst().userFullName());
        assertEquals("Read Shop", result.getFirst().shopName());
        assertEquals("shop@example.test", result.getFirst().shopEmail());
        assertEquals("12 Street", result.getFirst().pickupAddress());
        boundedQueries(5);
    }

    @Test void reputationHistoryDoesNotCalculateUnusedOrderMetrics() {
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE code='SELLER'", buyer);
        statistics.clear();
        assertEquals(0, reputation.history(buyer, PageRequest.of(0, 5)).totalElements());
        boundedQueries(4);
    }

    @Test void reputationHistoryKeepsSellerEligibilityRules() {
        assertThrows(NotFoundException.class, () -> reputation.history(buyer, PageRequest.of(0, 5)));
        jdbc.update("INSERT INTO seller_reputations(seller_id,updated_at) VALUES (?,now())", buyer);
        assertEquals(0, reputation.history(buyer, PageRequest.of(0, 5)).totalElements());
        assertThrows(NotFoundException.class, () -> reputation.history(UUID.randomUUID(), PageRequest.of(0, 5)));
    }

    @Test void buyerNegotiationsKeepLazyDetailsOwnershipAndPaginationWithBoundedQueries() {
        List<UUID> ids = new ArrayList<>();
        List<UUID> sellers = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            UUID seller = user("Negotiation seller " + i);
            sellers.add(seller);
            ids.add(negotiation(post(seller, i), buyer, i));
        }
        negotiation(post(user("Unrelated seller"), 100), user("Other buyer"), 100);
        statistics.clear();

        // No surrounding test transaction or Open Session in View: the service must own the session.
        var result = negotiations.getBuyerNegotiations(buyer,
                PageRequest.of(0, 3, Sort.by("createdAt").descending()));

        assertEquals(6, result.getTotalElements());
        assertEquals(2, result.getTotalPages());
        assertEquals(List.of(ids.get(5), ids.get(4), ids.get(3)), result.map(n -> n.id()).getContent());
        assertEquals(List.of("Post 5", "Post 4", "Post 3"), result.map(n -> n.postTitle()).getContent());
        assertEquals(List.of(sellers.get(5), sellers.get(4), sellers.get(3)), result.map(n -> n.sellerId()).getContent());
        assertTrue(result.stream().allMatch(n -> buyer.equals(n.buyerId())));
        assertTrue(result.stream().allMatch(n -> new BigDecimal("800.00").equals(n.offeredPrice())));
        assertTrue(result.stream().allMatch(n -> n.postId() != null && n.status() != null));
        boundedQueries(2);
    }

    @Test void sellerNegotiationsKeepLazyDetailsOwnershipAndPaginationWithBoundedQueries() {
        UUID seller = user("Seller");
        List<UUID> ids = new ArrayList<>();
        List<UUID> buyers = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            UUID negotiationBuyer = user("Negotiation buyer " + i);
            buyers.add(negotiationBuyer);
            ids.add(negotiation(post(seller, i), negotiationBuyer, i));
        }
        negotiation(post(user("Other seller"), 100), buyer, 100);
        statistics.clear();

        var result = negotiations.getSellerNegotiations(seller,
                PageRequest.of(1, 2, Sort.by("createdAt").descending()));

        assertEquals(6, result.getTotalElements());
        assertEquals(3, result.getTotalPages());
        assertEquals(1, result.getNumber());
        assertEquals(List.of(ids.get(3), ids.get(2)), result.map(n -> n.id()).getContent());
        assertEquals(List.of("Post 3", "Post 2"), result.map(n -> n.postTitle()).getContent());
        assertEquals(List.of(buyers.get(3), buyers.get(2)), result.map(n -> n.buyerId()).getContent());
        assertTrue(result.stream().allMatch(n -> seller.equals(n.sellerId())));
        boundedQueries(2);
    }

    @Test void emptyNegotiationPagesKeepTheirExistingResponses() {
        statistics.clear();
        var buyerPage = negotiations.getBuyerNegotiations(buyer, PageRequest.of(0, 50));
        var sellerPage = negotiations.getSellerNegotiations(buyer, PageRequest.of(0, 50));

        assertTrue(buyerPage.isEmpty());
        assertTrue(sellerPage.isEmpty());
        assertEquals(0, buyerPage.getTotalElements());
        assertEquals(0, sellerPage.getTotalElements());
        boundedQueries(2);
    }

    @Test void emptyListsKeepTheirExistingResponses() {
        assertTrue(chats.getUserRooms(buyer).isEmpty());
        assertTrue(credits.getPurchases(buyer, PageRequest.of(0, 5)).items().isEmpty());
        assertTrue(orders.getBuyerOrders(buyer, PageRequest.of(0, 5)).isEmpty());
        assertTrue(verifications.getVerificationHistory(buyer).isEmpty());
    }

    private UUID user(String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users(id,email,password_hash,account_status) VALUES (?,?,'hash','ACTIVE')",
                id, prefix + id + "@example.test");
        jdbc.update("INSERT INTO user_profiles(id,user_id,full_name) VALUES (?,?,?)", UUID.randomUUID(), id, name);
        return id;
    }

    private UUID post(UUID seller, int number) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO posts(id,user_id,category_id,title,status,price,created_at,published_at) VALUES (?,?,?,?,'ACTIVE',1000,?,?)",
                id, seller, category, "Post " + number, time(number), time(number));
        for (int i = 0; i < 2; i++) jdbc.update("INSERT INTO post_images(post_id,image_position,image_url) VALUES (?,?,?)",
                id, i, "https://image/" + number + "/" + i);
        return id;
    }

    private void message(UUID room, UUID sender, String content, int second) {
        jdbc.update("INSERT INTO chat_messages(message_id,room_id,sender_id,message_content,sent_at) VALUES (?,?,?,?,?)",
                UUID.randomUUID(), room, sender, content, time(second));
    }

    private UUID negotiation(UUID postId, UUID buyerId, int number) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO negotiations(id,post_id,buyer_id,offered_price,status,created_at,updated_at)
                VALUES (?,?,?,800,'PENDING',?,?)
                """, id, postId, buyerId, time(number), time(number));
        return id;
    }

    private UUID purchase(UUID user, int number) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO credit_purchases(id,user_id,listing_quantity,valuation_quantity,listing_unit_price,
                    valuation_unit_price,discount_min_quantity,discount_rate,subtotal,discount_amount,final_fee,currency,status,created_at)
                VALUES (?,?,1,0,1000,0,0,0,1000,0,1000,'VND','PAID',?)
                """, id, user, time(number));
        return id;
    }

    private UUID order(UUID seller, int number, boolean bank) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO orders(id,post_id,buyer_id,seller_id,final_price,shipping_fee,status,escrow_status,payment_method,created_at,updated_at)
                VALUES (?,?,?,?,1000,0,?,?,?, ?,?)
                """, id, post(seller, number), buyer, seller, bank ? "PENDING_PAYMENT" : "PROCESSING",
                bank ? "PENDING" : "HELD", bank ? "BANK_TRANSFER" : "WALLET", time(number), time(number));
        if (bank) jdbc.update("INSERT INTO deposit_requests(id,user_id,order_id,amount,code,status,created_at,expires_at) VALUES (?,?,?,1000,?,'PENDING',now(),now()+interval '1 day')",
                UUID.randomUUID(), buyer, id, "SCL" + UUID.randomUUID());
        return id;
    }

    private UUID linkedInspection(UUID orderId, String status, int second) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO inspection_orders(id,post_id,buyer_id,seller_id,order_id,status,inspection_fee,shipping_fee,created_at,updated_at)
                SELECT ?,post_id,buyer_id,seller_id,id,?,0,0,?,? FROM orders WHERE id=?
                """, id, status, time(second), time(second), orderId);
        return id;
    }

    private Timestamp time(int seconds) {
        return Timestamp.from(Instant.parse("2026-01-01T00:00:00Z").plusSeconds(seconds));
    }

    private void boundedQueries(long maximum) {
        assertTrue(statistics.getPrepareStatementCount() <= maximum,
                "Expected at most " + maximum + " statements, got " + statistics.getPrepareStatementCount());
    }
}

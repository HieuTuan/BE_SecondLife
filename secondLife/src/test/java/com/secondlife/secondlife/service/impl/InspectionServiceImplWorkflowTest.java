package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.InspectionAppealRequest;
import com.secondlife.secondlife.dto.request.InspectionAppointmentCounterRequest;
import com.secondlife.secondlife.dto.request.InspectionAppointmentRequest;
import com.secondlife.secondlife.enums.InspectionAppointmentShift;
import com.secondlife.secondlife.dto.request.InspectionBuyerRespondRequest;
import com.secondlife.secondlife.dto.request.InspectionBuyRequest;
import com.secondlife.secondlife.dto.request.InspectionRejectPurchaseRequest;
import com.secondlife.secondlife.dto.request.InspectionResultRequest;
import com.secondlife.secondlife.dto.request.InspectionStartRequest;
import com.secondlife.secondlife.dto.request.InspectionSellerRespondRequest;
import com.secondlife.secondlife.dto.request.ShippingAddress;
import com.secondlife.secondlife.dto.response.InspectionOrderResponse;
import com.secondlife.secondlife.dto.response.InspectionQuoteResponse;
import com.secondlife.secondlife.entity.InspectionOrder;
import com.secondlife.secondlife.entity.Item;
import com.secondlife.secondlife.entity.Negotiation;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.entity.Role;
import com.secondlife.secondlife.entity.Shipment;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.InspectionAppealStatus;
import com.secondlife.secondlife.enums.InspectionAppointmentStatus;
import com.secondlife.secondlife.enums.InspectionFeePayer;
import com.secondlife.secondlife.enums.InspectionOrderStatus;
import com.secondlife.secondlife.enums.InspectionOrderType;
import com.secondlife.secondlife.enums.InspectionScope;
import com.secondlife.secondlife.enums.InspectionSettlementOutcome;
import com.secondlife.secondlife.enums.NegotiationStatus;
import com.secondlife.secondlife.enums.NotificationType;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.exception.ForbiddenException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.integration.ai.AiChatGateway;
import com.secondlife.secondlife.mapper.InspectionCenterProfileMapper;
import com.secondlife.secondlife.mapper.InspectionOrderMapper;
import com.secondlife.secondlife.mapper.InspectionSealLogMapper;
import com.secondlife.secondlife.mapper.UserMapper;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.repository.InspectionSealLogRepository;
import com.secondlife.secondlife.repository.InspectionShippingQuoteRepository;
import com.secondlife.secondlife.repository.NegotiationRepository;
import com.secondlife.secondlife.repository.OrderRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.RoleRepository;
import com.secondlife.secondlife.repository.ShipmentRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.CommissionService;
import com.secondlife.secondlife.service.InspectionFeeSettlementService;
import com.secondlife.secondlife.service.InspectionOrderChecklistService;
import com.secondlife.secondlife.service.InspectionPricingService;
import com.secondlife.secondlife.service.ListingPublicationService;
import com.secondlife.secondlife.service.NotificationService;
import com.secondlife.secondlife.service.PaidOrderService;
import com.secondlife.secondlife.service.SellerReputationService;
import com.secondlife.secondlife.service.ShippingQuoteService;
import com.secondlife.secondlife.service.TamperSealService;
import com.secondlife.secondlife.service.WalletService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.Mock;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InspectionServiceImplWorkflowTest {

    @Mock
    private InspectionOrderRepository inspectionOrderRepository;

    @Mock
    private PostRepository postRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private NegotiationRepository negotiationRepository;

    @Mock
    private ShipmentRepository shipments;

    @Mock
    private InspectionShippingQuoteRepository inspectionShippingQuotes;

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private UserMapper userMapper;

    @Mock
    private ListingPublicationService publication;

    @Mock
    private InspectionPricingService inspectionPricingService;

    @Mock
    private WalletService walletService;

    @Mock
    private CommissionService commissions;

    @Mock
    private ShippingQuoteService shippingQuoteService;

    @Mock
    private PaidOrderService paidOrderService;

    @Mock
    private InspectionFeeSettlementService feeSettlementService;

    @Mock
    private SellerReputationService sellerReputationService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private InspectionSealLogRepository inspectionSealLogRepository;

    @Mock
    private TamperSealService tamperSealService;

    @Mock
    private AiChatGateway googleChatGateway;

    @Mock
    private InspectionOrderMapper inspectionOrderMapper;

    @Mock
    private InspectionSealLogMapper inspectionSealLogMapper;

    private ObjectMapper objectMapper = new ObjectMapper();

    private InspectionServiceImpl service;

    private User buyer;
    private User seller;
    private User inspector;
    private Post post;
    private InspectionOrder order;

    @BeforeEach
    void setUp() {
        service = new InspectionServiceImpl(
                inspectionOrderRepository,
                postRepository,
                orderRepository,
                negotiationRepository,
                shipments,
                inspectionShippingQuotes,
                userRepository,
                roleRepository,
                passwordEncoder,
                userMapper,
                publication,
                inspectionPricingService,
                walletService,
                commissions,
                shippingQuoteService,
                paidOrderService,
                feeSettlementService,
                sellerReputationService,
                objectMapper,
                notificationService,
                inspectionSealLogRepository,
                tamperSealService,
                googleChatGateway,
                mock(InspectionCenterProfileMapper.class),
                inspectionOrderMapper,
                inspectionSealLogMapper,
                24,
                new BigDecimal("0.05"), // 5% commitment deposit
                new BigDecimal("500000"),
                mock(InspectionOrderChecklistService.class),
                "test-cloud"
        );

        buyer = new User();
        buyer.setId(UUID.randomUUID());
        buyer.setEmail("buyer@test.com");

        seller = new User();
        seller.setId(UUID.randomUUID());
        seller.setEmail("seller@test.com");

        inspector = new User();
        inspector.setId(UUID.randomUUID());
        inspector.setEmail("inspector@test.com");

        post = new Post();
        post.setId(UUID.randomUUID());
        post.setTitle("iPhone 13 Pro Max");
        post.setPrice(new BigDecimal("10000000"));
        post.setStatus("ACTIVE");
        post.setUser(seller);

        order = new InspectionOrder();
        order.setId(UUID.randomUUID());
        order.setPost(post);
        order.setBuyer(buyer);
        order.setSeller(seller);
        order.setInspector(inspector);
        order.setStatus("WAITING_SELLER_APPROVAL");
        order.setOrderType(InspectionOrderType.AT_CENTER);
        order.setFeePayer(InspectionFeePayer.BUYER_PAYS);
        order.setInspectionScope(InspectionScope.BUYER_REQUEST);
        order.setInspectionFee(new BigDecimal("200000"));
        order.setShippingFee(new BigDecimal("30000"));
        order.setReturnShippingReserveFee(new BigDecimal("30000"));
        order.setBuyerFeeShare(new BigDecimal("260000"));
        order.setSellerFeeShare(BigDecimal.ZERO);
        order.setFinalItemPrice(new BigDecimal("10000000"));
    }

    @Test
    void assignmentExposesCustomerStatusAndNotifiesBothParties() {
        order.setInspector(null);
        order.setStatus("CONFIRMED_PENDING_DISPATCH");
        User center = new User();
        center.setId(UUID.randomUUID());
        center.addRole(new Role("INSPECTION_CENTER", "Center", null));
        order.setInspectionCenter(center);
        inspector.setManager(center);
        inspector.addRole(new Role("INSPECTOR", "Inspector", null));
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderRepository.save(order)).thenReturn(order);
        when(userRepository.findById(inspector.getId())).thenReturn(Optional.of(inspector));
        when(userRepository.findById(center.getId())).thenReturn(Optional.of(center));
        when(inspectionOrderMapper.toResponse(order)).thenAnswer(invocation ->
                InspectionOrderResponse.builder().status(order.getStatus()).inspectorId(order.getInspector().getId()).build());

        InspectionOrderResponse result = service.assignInspector(order.getId(), inspector.getId(), center.getId());

        assertEquals("DISPATCHED", order.getStatus());
        assertEquals("INSPECTING", objectMapper.valueToTree(result).get("customerStatus").asText());
        verify(notificationService).notifyInApp(eq(buyer.getId()), any(), any(), eq(NotificationType.INSPECTION),
                eq(order.getId()), eq("INSPECTION_ORDER"), eq("/buyer/inspections/" + order.getId()));
        verify(notificationService).notifyInApp(eq(seller.getId()), any(), any(), eq(NotificationType.INSPECTION),
                eq(order.getId()), eq("INSPECTION_ORDER"), eq("/seller/inspections/" + order.getId()));

        order.setStatus("INSPECTING");
        assertThrows(ConflictException.class,
                () -> service.assignInspector(order.getId(), inspector.getId(), center.getId()));

        assertEquals("INSPECTING", order.getStatus());
        verify(notificationService, times(2)).notifyInApp(any(), any(), any(), eq(NotificationType.INSPECTION), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"AT_CENTER", "AT_HOME"})
    void confirmationLocksAssignmentOnceAndPreservesInspectionSchedule(InspectionOrderType type) {
        order.setOrderType(type);
        order.setStatus("DISPATCHED");
        order.setAppointmentStatus(InspectionAppointmentStatus.CONFIRMED);
        Instant appointment = Instant.now().plusSeconds(3600);
        order.setAppointmentScheduledAt(appointment);
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderRepository.save(order)).thenReturn(order);

        service.confirmTask(inspector.getId(), order.getId());
        Instant confirmedAt = order.getInspectorConfirmedAt();
        service.confirmTask(inspector.getId(), order.getId());

        assertTrue(order.getInspectorConfirmed());
        assertTrue(order.getAssignmentLocked());
        assertNotNull(confirmedAt);
        assertEquals(confirmedAt, order.getInspectorConfirmedAt());
        assertEquals("DISPATCHED", order.getStatus());
        assertEquals(appointment, order.getAppointmentScheduledAt());
        assertNull(order.getHomeCheckedInAt());
        verify(inspectionOrderRepository, times(2)).findByIdForUpdate(order.getId());
        verify(inspectionOrderRepository).save(order);
    }

    @Test
    void onlyTheAssignedTechnicianCanConfirmAndPendingOrdersRemainUnconfirmed() {
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));

        assertThrows(ForbiddenException.class, () -> service.confirmTask(buyer.getId(), order.getId()));
        assertThrows(ConflictException.class, () -> service.confirmTask(inspector.getId(), order.getId()));
        order.setInspector(null);
        assertThrows(ForbiddenException.class, () -> service.confirmTask(inspector.getId(), order.getId()));

        assertFalse(order.getAssignmentLocked());
        assertFalse(order.getInspectorConfirmed());
        assertNull(order.getInspectorConfirmedAt());
        verify(inspectionOrderRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"INSPECTING", "INSPECTION_IN_PROGRESS", "PASSED", "FAILED", "COMPLETED",
            "DELIVERING_TO_BUYER", "DISPUTED", "CANCELLED", "PAYMENT_EXPIRED"})
    void assignmentRejectsStartedAndFinalizedOrdersEvenWithoutConfirmationFields(String state) {
        order.setStatus(state);
        order.setInspectorConfirmed(null);
        order.setAssignmentLocked(null);
        inspector.addRole(new Role("INSPECTOR", "Inspector", null));
        when(userRepository.findById(inspector.getId())).thenReturn(Optional.of(inspector));
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));

        assertThrows(ConflictException.class, () -> service.assignInspector(order.getId(), inspector.getId()));
        verify(inspectionOrderRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"confirmed", "locked", "confirmedAt", "checkedIn"})
    void assignmentRejectsEveryRecordedAcceptanceSignal(String signal) {
        order.setStatus("DISPATCHED");
        switch (signal) {
            case "confirmed" -> order.setInspectorConfirmed(true);
            case "locked" -> order.setAssignmentLocked(true);
            case "confirmedAt" -> order.setInspectorConfirmedAt(Instant.now());
            case "checkedIn" -> order.setHomeCheckedInAt(Instant.now());
        }
        inspector.addRole(new Role("INSPECTOR", "Inspector", null));
        when(userRepository.findById(inspector.getId())).thenReturn(Optional.of(inspector));
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));

        assertThrows(ConflictException.class, () -> service.assignInspector(order.getId(), inspector.getId()));
        assertEquals(inspector, order.getInspector());
        verify(inspectionOrderRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"confirm", "start", "result"})
    void anotherHubTechnicianCannotTakeOverAfterAcceptance(String action) {
        User anotherInspector = new User();
        anotherInspector.setId(UUID.randomUUID());
        anotherInspector.addRole(new Role("INSPECTOR", "Inspector", null));
        order.setStatus("DISPATCHED");
        order.setInspectorConfirmed(true);
        order.setInspectorConfirmedAt(Instant.now());
        order.setAssignmentLocked(true);
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));

        if ("confirm".equals(action)) {
            assertThrows(ForbiddenException.class,
                    () -> service.confirmTask(anotherInspector.getId(), order.getId()));
        } else {
            when(userRepository.findById(anotherInspector.getId())).thenReturn(Optional.of(anotherInspector));
            if ("start".equals(action)) {
                assertThrows(ConflictException.class,
                        () -> service.startInspection(anotherInspector.getId(), order.getId(), null));
            } else {
                assertThrows(ConflictException.class,
                        () -> service.submitResult(order.getId(), anotherInspector.getId(),
                                resultWithPhotos(List.of(proofPhoto()))));
            }
        }
        assertEquals(inspector, order.getInspector());
        assertEquals("DISPATCHED", order.getStatus());
        verify(inspectionOrderRepository, never()).save(any());
    }

    @Test
    void assignedHubTechnicianCanStartAfterConfirmation() {
        order.setStatus("DISPATCHED");
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderRepository.save(order)).thenReturn(order);

        service.confirmTask(inspector.getId(), order.getId());
        Instant confirmedAt = order.getInspectorConfirmedAt();
        service.startInspection(inspector.getId(), order.getId(), null);

        assertEquals("INSPECTING", order.getStatus());
        assertTrue(order.getInspectorConfirmed());
        assertTrue(order.getAssignmentLocked());
        assertEquals(confirmedAt, order.getInspectorConfirmedAt());
    }

    @Test
    void customerStatusKeepsUnassignedAppointmentsAndTerminalResults() {
        assertEquals("SCHEDULED", InspectionOrderResponse.builder().status("SCHEDULED").build().customerStatus());
        assertEquals("SCHEDULED", InspectionOrderResponse.builder().orderType(InspectionOrderType.AT_HOME)
                .status("SCHEDULED").inspectorId(inspector.getId()).build().customerStatus());
        assertEquals("INSPECTING", InspectionOrderResponse.builder().status("SCHEDULED").inspectorId(inspector.getId()).build().customerStatus());
        assertEquals("PASSED", InspectionOrderResponse.builder().status("PASSED").inspectorId(inspector.getId()).build().customerStatus());
    }

    @Test
    void finalizedLegacyInspectionCannotBeRestartedReassignedOrGivenANewSeal() {
        order.setStatus("FAILED");
        order.setChecklistSnapshotJson(null);
        inspector.addRole(new Role("INSPECTOR", "Inspector", null));
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(userRepository.findById(inspector.getId())).thenReturn(Optional.of(inspector));

        assertThrows(ConflictException.class, () -> service.startInspection(inspector.getId(), order.getId(), null));
        assertThrows(ConflictException.class, () -> service.assignInspector(order.getId(), inspector.getId()));
        order.setOrderType(InspectionOrderType.AT_HOME);
        assertThrows(ConflictException.class, () -> service.generateSealForOrder(inspector.getId(), order.getId()));
        assertThrows(ConflictException.class, () -> service.scheduleAppointment(seller.getId(), order.getId(), null));

        assertEquals("FAILED", order.getStatus());
        verify(inspectionOrderRepository, never()).save(any(InspectionOrder.class));
    }

    @Test
    @DisplayName("WP-Appointment: Người bán có thể hẹn lại lịch mới khi đang có đề xuất COUNTERED_BY_CENTER")
    void testSellerCanRescheduleWhenCounteredByCenter() {
        order.setOrderType(InspectionOrderType.AT_HOME);
        order.setStatus("CONFIRMED_PENDING_DISPATCH");
        order.setAppointmentStatus(InspectionAppointmentStatus.COUNTERED_BY_CENTER);
        order.setBuyerPaidAt(Instant.now());
        User center = new User();
        center.setId(UUID.randomUUID());
        center.addRole(new Role("INSPECTION_CENTER", "Center", null));
        order.setInspectionCenter(center);

        Instant tomorrow9Am = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))
                .plusDays(2)
                .withHour(9)
                .withMinute(0)
                .withSecond(0)
                .withNano(0)
                .toInstant();

        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderMapper.toResponse(order)).thenAnswer(inv ->
                InspectionOrderResponse.builder()
                        .appointmentStatus(order.getAppointmentStatus())
                        .appointmentScheduledAt(order.getAppointmentScheduledAt())
                        .build());

        InspectionAppointmentRequest req = new InspectionAppointmentRequest(tomorrow9Am, InspectionAppointmentShift.MORNING, "Tôi hẹn lại ca sáng");
        InspectionOrderResponse resp = service.scheduleAppointment(seller.getId(), order.getId(), req);

        assertEquals(InspectionAppointmentStatus.PENDING_CENTER_CONFIRMATION, resp.appointmentStatus());
        assertEquals(tomorrow9Am, order.getAppointmentScheduledAt());
        assertEquals(InspectionAppointmentShift.MORNING, order.getAppointmentShift());
        assertNull(order.getCounterScheduledAt());
        assertNull(order.getCounterShift());
        assertNull(order.getCounterNote());
        verify(notificationService).notifyInApp(eq(center.getId()), any(), any(), eq(NotificationType.INSPECTION), eq(order.getId()), any(), any());
    }

    @Test
    @DisplayName("WP-1: Không thể tạo đơn mới nếu bài đăng đang có đơn kiểm định ACTIVE")
    void testRequestInspectionThrowsConflictWhenActiveOrderExists() {
        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findActiveByPostId(post.getId())).thenReturn(Optional.of(new InspectionOrder()));

        InspectionBuyRequest req = new InspectionBuyRequest(
                post.getId(),
                InspectionOrderType.AT_CENTER,
                InspectionFeePayer.BUYER_PAYS,
                true,
                null,
                null,
                null,
                null,
                null, null, null, null, UUID.randomUUID()
        );

        assertThrows(ConflictException.class, () -> service.requestInspection(buyer.getId(), req));
    }

    @Test
    @DisplayName("WP-1b: Chặn buyer yêu cầu kiểm định lại nếu lần kiểm định đạt chuẩn chưa quá 60 ngày")
    void testRequestInspectionThrowsConflictWithin60DaysOfPassedInspection() {
        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findActiveByPostId(post.getId())).thenReturn(Optional.empty());
        Instant passedAt = Instant.now().minus(15, ChronoUnit.DAYS);
        when(inspectionOrderRepository.findLatestListingInspections(List.of(post.getId())))
                .thenReturn(List.of(listingInspection(post.getId(), passedAt)));

        InspectionBuyRequest req = new InspectionBuyRequest(
                post.getId(),
                InspectionOrderType.AT_CENTER,
                InspectionFeePayer.BUYER_PAYS,
                true,
                null,
                null,
                null,
                null,
                null, null, null, null, UUID.randomUUID()
        );

        assertThrows(ConflictException.class, () -> service.requestInspection(buyer.getId(), req));
        verify(inspectionOrderRepository, never()).save(any());
    }

    @Test
    @DisplayName("WP-1c: Cho phép buyer yêu cầu tái kiểm định nếu sản phẩm chưa bán sau 60 ngày")
    void testRequestInspectionAllowedAfter60DaysOfPassedInspection() {
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findActiveByPostId(post.getId())).thenReturn(Optional.empty());
        Instant passedAt = Instant.now().minus(61, ChronoUnit.DAYS);
        when(inspectionOrderRepository.findLatestListingInspections(List.of(post.getId())))
                .thenReturn(List.of(listingInspection(post.getId(), passedAt)));
        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(inspectionPricingService.calculateQuote(any())).thenReturn(InspectionQuoteResponse.builder()
                .baseInspectionFee(new BigDecimal("200000"))
                .shippingToCenterFee(new BigDecimal("30000"))
                .returnShippingReserveFee(new BigDecimal("30000"))
                .atCenterTotalFee(new BigDecimal("260000"))
                .build());
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        InspectionBuyRequest req = new InspectionBuyRequest(
                post.getId(),
                InspectionOrderType.AT_CENTER,
                InspectionFeePayer.BUYER_PAYS,
                true,
                null,
                null,
                null,
                null,
                null, null, null, null, UUID.randomUUID()
        );

        service.requestInspection(buyer.getId(), req);
        assertEquals("ACTIVE", post.getStatus());
        verify(inspectionOrderRepository).save(argThat(saved ->
                saved.getPost().equals(post) && saved.getBuyer().equals(buyer)
        ));
    }

    @Test
    @DisplayName("WP-1d: Chặn buyer tạo thêm yêu cầu khi đã đạt giới hạn 2 đơn kiểm định đang hoạt động")
    void testRequestInspectionRejectsWhenBuyerReachesMaxActiveLimit() {
        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findActiveByPostId(post.getId())).thenReturn(Optional.empty());
        when(inspectionOrderRepository.existsPendingProposalByPostAndBuyer(post.getId(), buyer.getId())).thenReturn(false);
        when(inspectionOrderRepository.countActiveBuyerRequests(buyer.getId())).thenReturn(2L);

        InspectionBuyRequest req = new InspectionBuyRequest(
                post.getId(), InspectionOrderType.AT_CENTER, InspectionFeePayer.BUYER_PAYS, true,
                null, null, null, null, null, null, null, null, UUID.randomUUID()
        );

        assertThrows(ConflictException.class, () -> service.requestInspection(buyer.getId(), req));
        verify(inspectionOrderRepository, never()).save(any());
    }

    @Test
    @DisplayName("WP-1e: Chặn cùng 1 buyer gửi 2 đề xuất đang chờ trên cùng 1 sản phẩm")
    void testRequestInspectionRejectsDuplicatePendingProposalBySameBuyer() {
        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findActiveByPostId(post.getId())).thenReturn(Optional.empty());
        when(inspectionOrderRepository.existsPendingProposalByPostAndBuyer(post.getId(), buyer.getId())).thenReturn(true);

        InspectionBuyRequest req = new InspectionBuyRequest(
                post.getId(), InspectionOrderType.AT_CENTER, InspectionFeePayer.BUYER_PAYS, true,
                null, null, null, null, null, null, null, null, UUID.randomUUID()
        );

        assertThrows(ConflictException.class, () -> service.requestInspection(buyer.getId(), req));
        verify(inspectionOrderRepository, never()).save(any());
    }

    @Test
    @DisplayName("WP-1f: Chốt ACCEPT kiểm định mới khóa RESERVED bài và tự động hủy đề xuất cạnh tranh khác")
    void testSellerAcceptLocksPostAndCancelsCompetingProposals() {
        User competingBuyer = new User();
        competingBuyer.setId(UUID.randomUUID());
        InspectionOrder competingOrder = new InspectionOrder();
        competingOrder.setId(UUID.randomUUID());
        competingOrder.setPost(post);
        competingOrder.setBuyer(competingBuyer);
        competingOrder.setSeller(seller);
        competingOrder.setStatus(InspectionOrderStatus.WAITING_SELLER_APPROVAL.name());

        order.setStatus(InspectionOrderStatus.WAITING_SELLER_APPROVAL.name());
        order.setOrderType(InspectionOrderType.AT_CENTER);
        order.setBuyerFeeShare(new BigDecimal("100000"));
        order.setSellerFeeShare(new BigDecimal("100000"));

        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findActiveByPostId(post.getId())).thenReturn(Optional.empty());
        when(inspectionOrderRepository.findPendingProposalsByPostId(post.getId()))
                .thenReturn(List.of(order, competingOrder));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.respondInspection(seller.getId(), order.getId(),
                new InspectionSellerRespondRequest("ACCEPT", null, null, true, null));

        assertEquals("RESERVED", post.getStatus());
        assertEquals(InspectionOrderStatus.WAITING_FEE_PAYMENT.name(), order.getStatus());
        assertEquals(InspectionOrderStatus.CANCELLED.name(), competingOrder.getStatus());
        verify(notificationService).notify(eq(competingBuyer.getId()), any(), any(),
                eq(NotificationType.INSPECTION), eq(competingOrder.getId()), any(), any());
    }

    @Test
    @DisplayName("WP-1g: Buyer ACCEPT đề xuất lại cũng khóa RESERVED bài và hủy đề xuất cạnh tranh khác")
    void testBuyerAcceptLocksPostAndCancelsCompetingProposals() {
        User competingBuyer = new User();
        competingBuyer.setId(UUID.randomUUID());
        InspectionOrder competingOrder = new InspectionOrder();
        competingOrder.setId(UUID.randomUUID());
        competingOrder.setPost(post);
        competingOrder.setBuyer(competingBuyer);
        competingOrder.setSeller(seller);
        competingOrder.setStatus(InspectionOrderStatus.WAITING_BUYER_APPROVAL.name());

        order.setStatus(InspectionOrderStatus.WAITING_BUYER_APPROVAL.name());
        order.setOrderType(InspectionOrderType.AT_CENTER);
        order.setBuyerFeeShare(new BigDecimal("100000"));
        order.setSellerFeeShare(new BigDecimal("100000"));

        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findActiveByPostId(post.getId())).thenReturn(Optional.empty());
        when(inspectionOrderRepository.findPendingProposalsByPostId(post.getId()))
                .thenReturn(List.of(order, competingOrder));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.respondInspectionByBuyer(buyer.getId(), order.getId(),
                new InspectionBuyerRespondRequest("ACCEPT", null, true, null));

        assertEquals("RESERVED", post.getStatus());
        assertEquals(InspectionOrderStatus.WAITING_FEE_PAYMENT.name(), order.getStatus());
        assertEquals(InspectionOrderStatus.CANCELLED.name(), competingOrder.getStatus());
        verify(notificationService).notify(eq(competingBuyer.getId()), any(), any(),
                eq(NotificationType.INSPECTION), eq(competingOrder.getId()), any(), any());
    }

    @Test
    @DisplayName("WP-1h: getProposalContext trả đúng hạn mức và ném NotFound khi bài không tồn tại")
    void testGetProposalContextChecksPostExistenceAndReturnsCounts() {
        Item item = new Item();
        item.setId(UUID.randomUUID());
        item.setName("Giỏ đựng đồ giặt");
        item.setInspectionSupported(false);
        post.setItem(item);

        when(postRepository.findById(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.countOtherPendingProposalsByPost(post.getId(), buyer.getId())).thenReturn(2L);
        when(inspectionOrderRepository.countActiveBuyerRequests(buyer.getId())).thenReturn(1L);
        when(inspectionOrderRepository.existsPendingProposalByPostAndBuyer(post.getId(), buyer.getId())).thenReturn(false);

        var ctx = service.getProposalContext(post.getId(), buyer.getId());
        assertEquals(post.getId(), ctx.postId());
        assertEquals(2L, ctx.otherPendingProposalsCount());
        assertEquals(1L, ctx.buyerActiveInspectionCount());
        assertEquals(2, ctx.maxActiveBuyerInspectionRequests());
        assertFalse(ctx.buyerAlreadyProposedOnPost());
        assertFalse(ctx.inspectionSupported());
        assertEquals("Giỏ đựng đồ giặt", ctx.itemName());

        UUID missingPostId = UUID.randomUUID();
        when(postRepository.findById(missingPostId)).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> service.getProposalContext(missingPostId, buyer.getId()));
    }

    @Test
    @DisplayName("WP-1i: Chặn gửi yêu cầu kiểm định khi loại sản phẩm (Item) tắt hỗ trợ kiểm định")
    void testRequestInspectionBlockedWhenItemDoesNotSupportInspection() {
        Item nonInspectable = new Item();
        nonInspectable.setId(UUID.randomUUID());
        nonInspectable.setName("Giỏ đựng đồ giặt");
        nonInspectable.setInspectionSupported(false);
        post.setItem(nonInspectable);

        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));

        InspectionBuyRequest req = new InspectionBuyRequest(
                post.getId(), InspectionOrderType.AT_HOME, InspectionFeePayer.BUYER_PAYS,
                true, null, null, null, null, null);

        assertThrows(ConflictException.class, () -> service.requestInspection(buyer.getId(), req));
        verify(inspectionOrderRepository, never()).save(any());
    }

    private InspectionOrderRepository.ListingInspection listingInspection(UUID postId, Instant inspectedAt) {
        return new InspectionOrderRepository.ListingInspection() {
            @Override
            public UUID getPostId() {
                return postId;
            }

            @Override
            public String getTamperSealId() {
                return "SL-SEAL-60D";
            }

            @Override
            public String getConditionGrade() {
                return "Good";
            }

            @Override
            public String getInspectionMethod() {
                return "AT_HOME";
            }

            @Override
            public Instant getInspectedAt() {
                return inspectedAt;
            }
        };
    }

    @Test
    @DisplayName("WP-2: Pre-listing inspection FAILED -> Bài đăng chuyển REJECTED và quyết toán phí")
    void testPreListingInspectionFailedRejectsPostAndSettlesFees() {
        order.setInspectionScope(InspectionScope.PRE_LISTING);
        order.setSellerPaidAt(Instant.now());
        order.setBuyerPaidAt(Instant.now());
        order.setStatus("INSPECTING");
        com.secondlife.secondlife.entity.Shipment inbound = new com.secondlife.secondlife.entity.Shipment();
        inbound.setLeg("SELLER_TO_CENTER");
        inbound.setStatus("DELIVERED");
        when(shipments.findByInspectionOrderIdOrderByCreatedAtAsc(order.getId())).thenReturn(List.of(inbound));

        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        InspectionResultRequest resultReq = new InspectionResultRequest(
                "FAILED",
                "Phát hiện máy đã qua sửa chữa nặng, linh kiện giả",
                null,
                null,
                null,
                null,
                70,
                "POOR",
                "unused-tem",
                "unused-barcode",
                null,
                List.of(proofPhoto())
        );

        service.submitResult(order.getId(), inspector.getId(), resultReq);

        assertEquals("FAILED", order.getStatus());
        assertEquals("REJECTED", post.getStatus());
        assertEquals(List.of(proofPhoto()), order.getEvidencePhotoUrls());
        assertNull(order.getTamperSealId());
        assertNull(order.getBarcode());
        assertNull(order.getAppealDeadline());
        assertEquals(InspectionAppealStatus.NONE, order.getAppealStatus());
        assertFalse(order.isReputationPenaltyApplied());
        verify(feeSettlementService).settle(order, InspectionSettlementOutcome.FAILED_INSPECTION, resultReq.note());
        verify(postRepository, times(1)).save(post);
    }

    @Test
    @DisplayName("Pre-listing AT_HOME PASSED -> Bỏ qua AI scan lại, cho READY_TO_PUBLISH và xóa rejectionReason")
    void testPreListingAtHomePassedMarksReadyToPublishWithoutAiRescan() {
        order.setOrderType(InspectionOrderType.AT_HOME);
        order.setInspectionScope(InspectionScope.PRE_LISTING);
        order.setFeePayer(InspectionFeePayer.SELLER_PAYS);
        order.setBuyerFeeShare(BigDecimal.ZERO);
        order.setBuyerCommitmentDeposit(BigDecimal.ZERO);
        order.setSellerPaidAt(Instant.now());
        order.setStatus("INSPECTING");
        post.setStatus("PENDING_INSPECTION");
        post.setRejectionReason("AI cũ từng cảnh báo");

        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        InspectionResultRequest resultReq = new InspectionResultRequest(
                "PASSED",
                "Máy hoạt động tốt, đúng mô tả",
                null,
                null,
                null,
                null,
                92,
                "GOOD",
                null,
                null,
                null,
                List.of(proofPhoto())
        );

        service.submitResult(order.getId(), inspector.getId(), resultReq);

        assertEquals("COMPLETED", order.getStatus());
        assertNull(post.getRejectionReason());
        verify(feeSettlementService).settle(order, InspectionSettlementOutcome.PRE_LISTING_PASSED, resultReq.note());
        verify(publication).markReadyToPublish(post);
        verifyNoInteractions(googleChatGateway);
    }

    @Test
    @DisplayName("Pre-listing AT_CENTER PASSED -> Bỏ qua AI scan lại, giữ PENDING_INSPECTION chờ trả hàng")
    void testPreListingAtCenterPassedKeepsPendingInspectionWithoutAiRescan() {
        order.setOrderType(InspectionOrderType.AT_CENTER);
        order.setInspectionScope(InspectionScope.PRE_LISTING);
        order.setFeePayer(InspectionFeePayer.SELLER_PAYS);
        order.setBuyerFeeShare(BigDecimal.ZERO);
        order.setBuyerCommitmentDeposit(BigDecimal.ZERO);
        order.setSellerPaidAt(Instant.now());
        order.setStatus("INSPECTING");
        post.setStatus("PENDING_INSPECTION");
        post.setRejectionReason("Lý do cũ");

        com.secondlife.secondlife.entity.Shipment inbound = new com.secondlife.secondlife.entity.Shipment();
        inbound.setLeg("SELLER_TO_CENTER");
        inbound.setStatus("DELIVERED");
        when(shipments.findByInspectionOrderIdOrderByCreatedAtAsc(order.getId())).thenReturn(List.of(inbound));
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        InspectionResultRequest resultReq = new InspectionResultRequest(
                "PASSED",
                "Đạt chuẩn tại trung tâm",
                null,
                null,
                null,
                null,
                95,
                "LIKE_NEW",
                null,
                null,
                null,
                List.of(proofPhoto())
        );

        service.submitResult(order.getId(), inspector.getId(), resultReq);

        assertEquals("COMPLETED", order.getStatus());
        assertEquals("PENDING_INSPECTION", post.getStatus());
        assertNull(post.getRejectionReason());
        verify(feeSettlementService).settle(order, InspectionSettlementOutcome.PRE_LISTING_PASSED, resultReq.note());
        verify(publication, never()).markReadyToPublish(any());
        verify(postRepository).save(post);
        verifyNoInteractions(googleChatGateway);
    }

    @ParameterizedTest
    @ValueSource(strings = {"AT_HOME", "AT_CENTER"})
    void buyerCanSaveDeliveryAddressOnlyWhileWaitingForPurchase(String inspectionType) {
        order.setOrderType(InspectionOrderType.valueOf(inspectionType));
        order.setStatus("PASSED");
        order.setFinalPaymentDeadline(Instant.now().plus(1, ChronoUnit.HOURS));
        var address = new ShippingAddress("Buyer", "0901234567", "Địa chỉ đã chọn", new BigDecimal("10.78"), new BigDecimal("106.7"));
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderMapper.toResponse(eq(order), any(), eq(address), isNull(), isNull()))
                .thenReturn(InspectionOrderResponse.builder().id(order.getId()).status("PASSED").build());

        assertThrows(ForbiddenException.class, () -> service.updatePurchaseDeliveryAddress(seller.getId(), order.getId(), address));
        var updated = service.updatePurchaseDeliveryAddress(buyer.getId(), order.getId(), address);

        assertEquals(address, updated.buyerDeliveryAddress());
        assertEquals(address, objectMapper.readValue(order.getBuyerDeliveryAddressJson(), ShippingAddress.class));
        order.setFinalPaymentDeadline(Instant.now().minusSeconds(1));
        assertThrows(ConflictException.class, () -> service.updatePurchaseDeliveryAddress(buyer.getId(), order.getId(), address));
        order.setStatus("DELIVERING_TO_BUYER");
        assertThrows(ConflictException.class, () -> service.updatePurchaseDeliveryAddress(buyer.getId(), order.getId(), address));
    }

    @Test
    void homeCheckInRequiresFundedAppointmentAndAssignedTechnician() {
        order.setOrderType(InspectionOrderType.AT_HOME);
        order.setStatus("SCHEDULED");
        order.setAppointmentScheduledAt(Instant.now().plusSeconds(60));
        order.setAppointmentStatus(InspectionAppointmentStatus.CONFIRMED);
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));

        assertThrows(ForbiddenException.class, () -> service.getOrCreateHomeCheckInCode(buyer.getId(), order.getId()));
        assertThrows(ConflictException.class, () -> service.getOrCreateHomeCheckInCode(seller.getId(), order.getId()));

        order.setBuyerPaidAt(Instant.now());
        var code = service.getOrCreateHomeCheckInCode(seller.getId(), order.getId()).code();
        assertEquals(code, service.getOrCreateHomeCheckInCode(seller.getId(), order.getId()).code());
        assertThrows(ForbiddenException.class, () -> service.startInspection(buyer.getId(), order.getId(),
                new InspectionStartRequest(code.toString(), null, null)));
        assertThrows(BadRequestException.class, () -> service.startInspection(inspector.getId(), order.getId(),
                new InspectionStartRequest(UUID.randomUUID().toString(), null, null)));
        assertThrows(ConflictException.class, () -> service.submitResult(order.getId(), inspector.getId(),
                resultWithPhotos(null)));

        when(inspectionOrderRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service.startInspection(inspector.getId(), order.getId(), new InspectionStartRequest(code.toString(), null, null));
        Instant checkedInAt = order.getHomeCheckedInAt();
        service.startInspection(inspector.getId(), order.getId(), new InspectionStartRequest(code.toString(), null, null));

        assertNotNull(checkedInAt);
        assertEquals(checkedInAt, order.getHomeCheckedInAt());
        assertEquals("INSPECTING", order.getStatus());
        assertNull(order.getHomeCheckInCode());
        assertTrue(order.getInspectorConfirmed());
        assertTrue(order.getAssignmentLocked());
        assertNotNull(order.getInspectorConfirmedAt());
        verify(inspectionOrderRepository).save(order);
    }

    @ParameterizedTest
    @ValueSource(ints = {-31, 31})
    void homeCheckInRejectsRequestsOutsideAppointmentWindow(int appointmentOffsetMinutes) {
        order.setOrderType(InspectionOrderType.AT_HOME);
        order.setStatus("SCHEDULED");
        order.setBuyerPaidAt(Instant.now());
        order.setAppointmentScheduledAt(Instant.now().plus(appointmentOffsetMinutes, ChronoUnit.MINUTES));
        order.setAppointmentStatus(InspectionAppointmentStatus.CONFIRMED);
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));

        ConflictException error = assertThrows(ConflictException.class, () -> service.startInspection(
                inspector.getId(), order.getId(), new InspectionStartRequest(order.getId().toString(), null, null)));
        assertTrue(error.getMessage().contains(appointmentOffsetMinutes < 0 ? "hẹn lại" : "30 phút trước"));
        assertNull(order.getHomeCheckedInAt());
        assertEquals("SCHEDULED", order.getStatus());
        verify(inspectionOrderRepository, never()).save(any());
    }

    @Test
    void centerCanProposeNewAppointmentOnlyAfterMissedCheckIn() {
        User center = new User();
        center.setId(UUID.randomUUID());
        center.addRole(new Role("INSPECTION_CENTER", "Center", null));
        order.setInspectionCenter(center);
        order.setOrderType(InspectionOrderType.AT_HOME);
        order.setStatus("DISPATCHED");
        order.setBuyerPaidAt(Instant.now());
        order.setAppointmentStatus(InspectionAppointmentStatus.CONFIRMED);
        order.setAppointmentScheduledAt(Instant.now().minus(15, ChronoUnit.MINUTES));
        order.setInspectorConfirmed(true);
        order.setInspectorConfirmedAt(Instant.now());
        order.setAssignmentLocked(true);
        order.setHomeCheckInCode(UUID.randomUUID());
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(userRepository.findById(center.getId())).thenReturn(Optional.of(center));

        Instant newTime = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1)
                .withHour(9).withMinute(0).withSecond(0).withNano(0).toInstant();
        var request = new InspectionAppointmentCounterRequest(newTime, InspectionAppointmentShift.MORNING, "Quá hạn check-in");
        assertThrows(ConflictException.class, () -> service.counterAppointment(center.getId(), order.getId(), request));

        order.setAppointmentScheduledAt(Instant.now().minus(31, ChronoUnit.MINUTES));
        order.setHomeCheckedInAt(Instant.now().minus(35, ChronoUnit.MINUTES));
        assertThrows(ConflictException.class, () -> service.counterAppointment(center.getId(), order.getId(), request));
        order.setHomeCheckedInAt(null);
        assertThrows(ConflictException.class, () -> service.getOrCreateHomeCheckInCode(seller.getId(), order.getId()));
        assertThrows(ConflictException.class, () -> service.confirmTask(inspector.getId(), order.getId()));
        service.counterAppointment(center.getId(), order.getId(), request);

        assertEquals(InspectionAppointmentStatus.COUNTERED_BY_CENTER, order.getAppointmentStatus());
        assertEquals("CONFIRMED_PENDING_DISPATCH", order.getStatus());
        assertEquals(newTime, order.getCounterScheduledAt());
        assertNull(order.getInspector());
        assertNull(order.getHomeCheckInCode());
        assertNull(order.getInspectorConfirmedAt());
        assertFalse(order.getAssignmentLocked());
        assertFalse(order.getInspectorConfirmed());

        service.acceptAppointmentCounter(seller.getId(), order.getId());
        assertEquals(InspectionAppointmentStatus.CONFIRMED, order.getAppointmentStatus());
        assertEquals("SCHEDULED", order.getStatus());
        assertEquals(newTime, order.getAppointmentScheduledAt());
    }

    @Test
    void sellerReschedulingAfterCenterCounterRejectsCenterProposalOrPreviousSellerSlot() {
        User center = new User();
        center.setId(UUID.randomUUID());
        center.addRole(new Role("INSPECTION_CENTER", "Center", null));

        Instant originalSellerSlot = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1)
                .withHour(8).withMinute(0).withSecond(0).withNano(0).toInstant();
        Instant centerCounterSlot = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1)
                .withHour(8).withMinute(30).withSecond(0).withNano(0).toInstant();
        Instant newDifferentSlot = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1)
                .withHour(10).withMinute(0).withSecond(0).withNano(0).toInstant();

        order.setOrderType(InspectionOrderType.AT_HOME);
        order.setInspectionScope(InspectionScope.PRE_LISTING);
        order.setFeePayer(InspectionFeePayer.SELLER_PAYS);
        order.setBuyerFeeShare(BigDecimal.ZERO);
        order.setSellerFeeShare(BigDecimal.valueOf(89678));
        order.setStatus("CONFIRMED_PENDING_DISPATCH");
        order.setSellerPaidAt(Instant.now());
        order.setInspectionCenter(center);
        order.setAppointmentStatus(InspectionAppointmentStatus.COUNTERED_BY_CENTER);
        order.setAppointmentScheduledAt(originalSellerSlot);
        order.setAppointmentShift(InspectionAppointmentShift.MORNING);
        order.setCounterScheduledAt(centerCounterSlot);
        order.setCounterShift(InspectionAppointmentShift.MORNING);
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));

        assertThrows(BadRequestException.class, () -> service.scheduleAppointment(
                seller.getId(),
                order.getId(),
                new InspectionAppointmentRequest(centerCounterSlot, InspectionAppointmentShift.MORNING, "trùng đề xuất trung tâm")
        ));
        assertThrows(BadRequestException.class, () -> service.scheduleAppointment(
                seller.getId(),
                order.getId(),
                new InspectionAppointmentRequest(originalSellerSlot, InspectionAppointmentShift.MORNING, "trùng lịch cũ")
        ));

        service.scheduleAppointment(
                seller.getId(),
                order.getId(),
                new InspectionAppointmentRequest(newDifferentSlot, InspectionAppointmentShift.MORNING, "đổi sang 10h")
        );
        assertEquals(InspectionAppointmentStatus.PENDING_CENTER_CONFIRMATION, order.getAppointmentStatus());
        assertEquals(newDifferentSlot, order.getAppointmentScheduledAt());
    }

    @Test
    void centerResultRequiresUploadedPhotosAndDoesNotGenerateSeal() {
        order.setStatus("INSPECTING");
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));

        assertThrows(BadRequestException.class, () -> service.submitResult(order.getId(), inspector.getId(),
                resultWithPhotos(null)));
        assertThrows(BadRequestException.class, () -> service.submitResult(order.getId(), inspector.getId(),
                resultWithPhotos(List.of("https://example.com/photo.jpg"))));
        assertThrows(ConflictException.class, () -> service.generateSealForOrder(inspector.getId(), order.getId()));
        verifyNoInteractions(tamperSealService);
    }

    private InspectionResultRequest resultWithPhotos(List<String> photos) {
        return new InspectionResultRequest("FAILED", "Kiểm tra thực tế", null, null, null, null,
                null, null, null, null, null, photos);
    }

    private String proofPhoto() {
        return "https://res.cloudinary.com/test-cloud/image/upload/v123/secondlife/inspections/proofs/"
                + "781527ed-cfd8-4573-bb08-ad981683c50e.jpg";
    }

    @Test
    @DisplayName("WP-3: Người bán phản hồi COUNTER -> Đổi trạng thái sang WAITING_BUYER_APPROVAL và cập nhật thời hạn")
    void testSellerCounterProposalTransitionsToWaitingBuyerApproval() {
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        InspectionSellerRespondRequest counterReq = new InspectionSellerRespondRequest(
                "COUNTER",
                null,
                InspectionFeePayer.SPLIT_50_50,
                false,
                null
        );

        service.respondInspection(seller.getId(), order.getId(), counterReq);

        assertEquals(InspectionOrderStatus.WAITING_BUYER_APPROVAL.name(), order.getStatus());
        assertEquals(InspectionFeePayer.SPLIT_50_50, order.getFeePayer());
        assertNotNull(order.getApprovalDeadline());
    }

    @Test
    @DisplayName("Người bán đồng ý kiểm định -> Hạn đóng phí 12 giờ")
    void sellerAcceptSetsTwelveHourFeeDeadline() {
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var request = new InspectionSellerRespondRequest("ACCEPT", null, null, true, null);

        Instant startedAt = Instant.now();
        service.respondInspection(seller.getId(), order.getId(), request);

        assertEquals(InspectionOrderStatus.WAITING_FEE_PAYMENT.name(), order.getStatus());
        assertFeePaymentDeadline(startedAt);
    }

    @Test
    @DisplayName("WP-3: Người mua phản hồi ACCEPT -> Chuyển WAITING_FEE_PAYMENT với hạn đóng phí 12 giờ")
    void testBuyerAcceptCounterTransitionsToWaitingFeePayment() {
        order.setStatus(InspectionOrderStatus.WAITING_BUYER_APPROVAL.name());
        order.setApprovalDeadline(Instant.now().plus(12, ChronoUnit.HOURS));

        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        InspectionBuyerRespondRequest acceptReq = new InspectionBuyerRespondRequest("ACCEPT", null, true, null);

        Instant startedAt = Instant.now();
        service.respondInspectionByBuyer(buyer.getId(), order.getId(), acceptReq);

        assertEquals(InspectionOrderStatus.WAITING_FEE_PAYMENT.name(), order.getStatus());
        assertFeePaymentDeadline(startedAt);
        assertNull(order.getApprovalDeadline());
    }

    @ParameterizedTest
    @CsvSource({"BUYER_PAYS,260000,0", "SELLER_PAYS,0,260000", "SPLIT_50_50,130000,130000"})
    void counterProposalSplitsAllFeesAndDisablesCashSimulation(InspectionFeePayer payer,
            BigDecimal buyerDue, BigDecimal sellerDue) {
        order.setCashShippingSimulation(true);
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.respondInspection(seller.getId(), order.getId(),
                new InspectionSellerRespondRequest("COUNTER", null, payer, false, null));

        assertFalse(order.isCashShippingSimulation());
        assertTrue(order.isCorporateShipping());
        assertEquals(0, buyerDue.compareTo(order.getBuyerFeeShare()));
        assertEquals(0, sellerDue.compareTo(order.getSellerFeeShare()));
    }

    @Test
    void invalidCounterOffersLeaveTheLatestProposalOpenForAcceptance() {
        order.setBuyerFeePercent(30);
        order.setFeePayer(InspectionFeePayer.CUSTOM);
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var invalidStep = new InspectionSellerRespondRequest("COUNTER", null, null, false, null,
                new BigDecimal("62.5"));
        assertThrows(BadRequestException.class, () -> service.respondInspection(seller.getId(), order.getId(), invalidStep));

        service.respondInspection(seller.getId(), order.getId(),
                new InspectionSellerRespondRequest("COUNTER", null, null, false, null, BigDecimal.valueOf(20)));
        Instant buyerDeadline = order.getApprovalDeadline();
        for (int ratio : List.of(20, 30, 75)) {
            var invalid = new InspectionBuyerRespondRequest("COUNTER", null, null, null, BigDecimal.valueOf(ratio));
            var error = assertThrows(BadRequestException.class,
                    () -> service.respondInspectionByBuyer(buyer.getId(), order.getId(), invalid));
            assertTrue(error.getMessage().contains("nằm giữa"));
        }
        verify(inspectionOrderRepository, times(1)).save(order);
        assertEquals(InspectionOrderStatus.WAITING_BUYER_APPROVAL.name(), order.getStatus());
        assertEquals(buyerDeadline, order.getApprovalDeadline());
        assertEquals(20, order.getBuyerFeePercent());
        assertEquals(30, order.getPreviousBuyerFeePercent());

        service.respondInspectionByBuyer(buyer.getId(), order.getId(),
                new InspectionBuyerRespondRequest("COUNTER", null, null, null, BigDecimal.valueOf(25)));
        Instant sellerDeadline = order.getApprovalDeadline();

        var exhausted = new InspectionSellerRespondRequest("COUNTER", null, null, false, null, BigDecimal.valueOf(30));
        var error = assertThrows(BadRequestException.class,
                () -> service.respondInspection(seller.getId(), order.getId(), exhausted));
        assertTrue(error.getMessage().contains("Không còn tỷ lệ trung gian"));
        verify(inspectionOrderRepository, times(2)).save(order);
        assertEquals(InspectionOrderStatus.WAITING_SELLER_APPROVAL.name(), order.getStatus());
        assertEquals(sellerDeadline, order.getApprovalDeadline());
        assertEquals(25, order.getBuyerFeePercent());
        assertEquals(20, order.getPreviousBuyerFeePercent());
        assertEquals(0, BigDecimal.valueOf(65000).compareTo(order.getBuyerFeeShare()));
        assertEquals(0, BigDecimal.valueOf(195000).compareTo(order.getSellerFeeShare()));

        service.respondInspection(seller.getId(), order.getId(),
                new InspectionSellerRespondRequest("ACCEPT", null, null, true, null));
        assertEquals(InspectionOrderStatus.WAITING_FEE_PAYMENT.name(), order.getStatus());
        assertEquals(25, order.getBuyerFeePercent());
    }

    private void assertFeePaymentDeadline(Instant startedAt) {
        Instant deadline = order.getPaymentDeadline();
        assertNotNull(deadline);
        assertFalse(deadline.isBefore(startedAt.plus(12, ChronoUnit.HOURS)));
        assertFalse(deadline.isAfter(Instant.now().plus(12, ChronoUnit.HOURS)));
    }

    @Test
    @DisplayName("WP-3: Scheduler quét các đơn hết hạn duyệt 24h -> Tự động hủy và khôi phục trạng thái post")
    void testProcessExpiredApprovalsCancelsOrderAndRestoresPost() {
        order.setStatus(InspectionOrderStatus.WAITING_SELLER_APPROVAL.name());
        order.setApprovalDeadline(Instant.now().minus(1, ChronoUnit.HOURS));
        post.setStatus("RESERVED");

        when(inspectionOrderRepository.findExpiredApprovalOrders(any())).thenReturn(List.of(order));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.processExpiredApprovals();

        assertEquals(InspectionOrderStatus.CANCELLED.name(), order.getStatus());
        assertEquals("ACTIVE", post.getStatus());
        verify(postRepository, times(1)).save(post);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("WP-4: Yêu cầu kiểm định có kèm negotiationId -> Khóa giá finalItemPrice theo thương lượng")
    void testRequestInspectionWithNegotiationLocksAgreedPrice(boolean cashShipping) {
        UUID negotiationId = UUID.randomUUID();
        Negotiation negotiation = new Negotiation();
        negotiation.setId(negotiationId);
        negotiation.setBuyer(buyer);
        negotiation.setPost(post);
        negotiation.setStatus(NegotiationStatus.ACCEPTED);
        negotiation.setOfferedPrice(new BigDecimal("9000000")); // Giảm từ 10tr xuống 9tr
        negotiation.setExpiredAt(Instant.now().plus(24, ChronoUnit.HOURS));

        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findActiveByPostId(post.getId())).thenReturn(Optional.empty());
        when(userRepository.findById(buyer.getId())).thenReturn(Optional.of(buyer));
        when(negotiationRepository.findById(negotiationId)).thenReturn(Optional.of(negotiation));

        InspectionQuoteResponse mockQuote = InspectionQuoteResponse.builder()
                .baseInspectionFee(new BigDecimal("200000"))
                .shippingToCenterFee(new BigDecimal("30000"))
                .returnShippingReserveFee(new BigDecimal("30000"))
                .atCenterTotalFee(new BigDecimal("260000"))
                .cashShippingSimulationEnabled(cashShipping)
                .build();
        when(inspectionPricingService.calculateQuote(any())).thenReturn(mockQuote);
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        InspectionBuyRequest req = new InspectionBuyRequest(
                post.getId(),
                InspectionOrderType.AT_CENTER,
                InspectionFeePayer.SPLIT_50_50,
                true,
                null,
                null,
                null,
                null,
                negotiationId, null, null, null, UUID.randomUUID()
        );

        service.requestInspection(buyer.getId(), req);

        verify(inspectionOrderRepository).save(argThat(saved ->
                saved.getFinalItemPrice().compareTo(new BigDecimal("9000000")) == 0 &&
                saved.getBuyerCommitmentDeposit().compareTo(new BigDecimal("450000.00")) == 0 &&
                !saved.isCashShippingSimulation() && saved.isCorporateShipping() &&
                saved.getBuyerFeeShare().compareTo(new BigDecimal("130000")) == 0 &&
                saved.getSellerFeeShare().compareTo(BigDecimal.valueOf(130000)) == 0
        ));
    }

    @Test
    @DisplayName("WP-7: Người mua từ chối mua tiếp -> settle với PASSED_BUYER_DEFAULTED và hủy đơn")
    void testRejectFinalPurchaseSettlesDefaultAndCancels() {
        order.setStatus(InspectionOrderStatus.PASSED.name());
        when(inspectionOrderRepository.findPostId(order.getId())).thenReturn(Optional.of(post.getId()));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));

        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        InspectionRejectPurchaseRequest rejectReq = new InspectionRejectPurchaseRequest("Tôi đổi ý không mua nữa");

        service.rejectFinalPurchase(buyer.getId(), order.getId(), rejectReq);

        assertEquals(InspectionOrderStatus.CANCELLED.name(), order.getStatus());
        verify(feeSettlementService, times(1)).settle(eq(order), eq(InspectionSettlementOutcome.PASSED_BUYER_DEFAULTED), contains("Tôi đổi ý"));
    }

    @Test
    void expiredFinalPaymentSettlesOnlyOnce() {
        order.setStatus(InspectionOrderStatus.PASSED.name());
        order.setFinalPaymentDeadline(Instant.now().minusSeconds(30));
        post.setStatus("RESERVED");
        when(inspectionOrderRepository.findPostId(order.getId())).thenReturn(Optional.of(post.getId()));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));

        service.processExpiredFinalPayment(order.getId());
        service.processExpiredFinalPayment(order.getId());

        assertEquals(InspectionOrderStatus.CANCELLED.name(), order.getStatus());
        assertEquals("ACTIVE", post.getStatus());
        verify(feeSettlementService).settle(eq(order), eq(InspectionSettlementOutcome.PASSED_BUYER_DEFAULTED), any());
        verify(inspectionOrderRepository).save(order);
    }

    @Test
    @DisplayName("AT_CENTER buyer request keeps post in RETURNING while Hub has not delivered item back to seller")
    void hubInspectionEndKeepsPostReturningUntilCenterToSellerDelivered() {
        order.setOrderType(InspectionOrderType.AT_CENTER);
        order.setInspectionScope(InspectionScope.BUYER_REQUEST);
        order.setOrder(null);
        order.setStatus(InspectionOrderStatus.PASSED.name());
        post.setStatus("RESERVED");

        Shipment inbound = new Shipment();
        inbound.setLeg("SELLER_TO_CENTER");
        inbound.setStatus("DELIVERED");
        Shipment outbound = new Shipment();
        outbound.setLeg("CENTER_TO_SELLER");
        outbound.setStatus("READY_TO_PICK");

        when(shipments.findByInspectionOrderIdOrderByCreatedAtAsc(order.getId())).thenReturn(List.of(inbound, outbound));
        when(inspectionOrderRepository.findPostId(order.getId())).thenReturn(Optional.of(post.getId()));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.rejectFinalPurchase(buyer.getId(), order.getId(), new InspectionRejectPurchaseRequest("Không mua nữa"));

        assertEquals(InspectionOrderStatus.CANCELLED.name(), order.getStatus());
        assertEquals("RETURNING", post.getStatus());
        verify(postRepository).save(post);
    }

    @Test
    @DisplayName("Expired final payment at Hub keeps post in RETURNING until Hub returns item")
    void expiredFinalPaymentAtHubKeepsPostReturningUntilDelivered() {
        order.setOrderType(InspectionOrderType.AT_CENTER);
        order.setInspectionScope(InspectionScope.BUYER_REQUEST);
        order.setOrder(null);
        order.setStatus(InspectionOrderStatus.PASSED.name());
        order.setFinalPaymentDeadline(Instant.now().minusSeconds(30));
        post.setStatus("RESERVED");

        Shipment inbound = new Shipment();
        inbound.setLeg("SELLER_TO_CENTER");
        inbound.setStatus("DELIVERED");

        when(shipments.findByInspectionOrderIdOrderByCreatedAtAsc(order.getId())).thenReturn(List.of(inbound));
        when(inspectionOrderRepository.findPostId(order.getId())).thenReturn(Optional.of(post.getId()));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));

        service.processExpiredFinalPayment(order.getId());

        assertEquals("RETURNING", post.getStatus());
        verify(postRepository).save(post);
    }

    @Test
    void expiredFinalPaymentSkipsAnOrderAlreadyPaid() {
        order.setStatus(InspectionOrderStatus.PASSED.name());
        order.setFinalPaymentDeadline(Instant.now().minusSeconds(30));
        order.setFinalPaymentPaidAt(Instant.now());
        when(inspectionOrderRepository.findPostId(order.getId())).thenReturn(Optional.of(post.getId()));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));

        service.processExpiredFinalPayment(order.getId());

        verifyNoInteractions(feeSettlementService);
        verify(inspectionOrderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Appeal: Người bán gửi khiếu nại trong 24h -> Chuyển PENDING_REVIEW")
    void testSellerSubmitAppealWithin24h() {
        order.setStatus("FAILED");
        order.setAppealDeadline(Instant.now().plus(20, ChronoUnit.HOURS));
        order.setAppealStatus(InspectionAppealStatus.NONE);

        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        InspectionAppealRequest appealReq = new InspectionAppealRequest(
                "KTV đánh giá nhầm mã màn hình, máy nguyên zin",
                List.of("https://res.cloudinary.com/proof1.jpg"),
                null,
                "Có video đóng gói đối chứng"
        );

        service.submitAppeal(seller.getId(), order.getId(), appealReq);

        assertEquals(InspectionAppealStatus.PENDING_REVIEW, order.getAppealStatus());
        assertEquals("KTV đánh giá nhầm mã màn hình, máy nguyên zin", order.getAppealReason());
    }

    @Test
    @DisplayName("Appeal: Quá hạn 24h không khiếu nại -> Scheduler trừ điểm uy tín người bán")
    void testProcessExpiredAppealsAppliesReputationPenalty() {
        order.setStatus("FAILED");
        order.setAppealDeadline(Instant.now().minus(1, ChronoUnit.HOURS));
        order.setAppealStatus(InspectionAppealStatus.NONE);
        order.setReputationPenaltyApplied(false);
        order.setConditionScore(30); // score < 40 -> serious mismatch

        when(inspectionOrderRepository.findExpiredAppeals(any())).thenReturn(List.of(order));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.processExpiredAppeals();

        assertTrue(order.isReputationPenaltyApplied());
        assertEquals(new BigDecimal("40.00"), order.getReputationPenaltyPoints());
        verify(sellerReputationService, times(1)).recordInspectionFailurePenalty(
                eq(seller.getId()),
                eq(order.getId()),
                eq(new BigDecimal("40.00")),
                any(),
                eq(true)
        );
    }

    @Test
    @DisplayName("Appeal: Người bán tự nguyện bấm chấp nhận kết quả FAILED sớm -> trừ điểm uy tín ngay")
    void testSellerVoluntarilyAcceptsFailedResult() {
        order.setStatus("FAILED");
        order.setAppealDeadline(Instant.now().plus(12, ChronoUnit.HOURS));
        order.setAppealStatus(InspectionAppealStatus.NONE);
        order.setReputationPenaltyApplied(false);

        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));
        when(inspectionOrderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.acceptFailedResult(seller.getId(), order.getId());

        assertTrue(order.isReputationPenaltyApplied());
        assertNull(order.getAppealDeadline());
        verify(sellerReputationService, times(1)).recordInspectionFailurePenalty(
                eq(seller.getId()),
                eq(order.getId()),
                any(),
                any(),
                anyBoolean()
        );
    }

    @Test
    @DisplayName("Final Purchase: từ chối paymentMethod=BANK_TRANSFER để tránh trừ ví và tạo đơn thiếu DepositRequest")
    void testConfirmFinalPurchaseRejectsNonWalletPaymentMethod() {
        order.setStatus("PASSED");
        order.setFinalPaymentDeadline(Instant.now().plus(3, ChronoUnit.HOURS));
        order.setFinalPaymentPaidAt(null);
        order.setOrder(null);
        order.setFinalItemPrice(new BigDecimal("2000000"));
        UUID quoteId = UUID.randomUUID();

        when(inspectionOrderRepository.findPostId(order.getId())).thenReturn(Optional.of(post.getId()));
        when(postRepository.findByIdForUpdate(post.getId())).thenReturn(Optional.of(post));
        when(inspectionOrderRepository.findByIdForUpdate(order.getId())).thenReturn(Optional.of(order));

        var request = new com.secondlife.secondlife.dto.request.ConfirmInspectionPurchaseRequest(
                UUID.randomUUID(),
                quoteId,
                com.secondlife.secondlife.enums.OrderPaymentMethod.BANK_TRANSFER,
                null
        );

        assertThrows(BadRequestException.class, () -> service.confirmFinalPurchase(buyer.getId(), order.getId(), request));
        verify(orderRepository, never()).saveAndFlush(any());
        verify(paidOrderService, never()).complete(any(), anyBoolean());
    }
}

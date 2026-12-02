package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.config.LalamoveProperties;
import com.secondlife.secondlife.dto.request.LalamoveAllocationItemRequest;
import com.secondlife.secondlife.dto.request.LalamovePaymentAllocateRequest;
import com.secondlife.secondlife.dto.request.LalamovePaymentCreateRequest;
import com.secondlife.secondlife.dto.response.FundSourceTransactionResponse;
import com.secondlife.secondlife.dto.response.LalamoveExpenseSummaryResponse;
import com.secondlife.secondlife.dto.response.LalamovePaymentAllocationResponse;
import com.secondlife.secondlife.dto.response.LalamovePaymentResponse;
import com.secondlife.secondlife.dto.response.ShipmentExpenseItemResponse;
import com.secondlife.secondlife.entity.LalamovePayment;
import com.secondlife.secondlife.entity.LalamovePaymentAllocation;
import com.secondlife.secondlife.entity.PlatformFundSourceAccount;
import com.secondlife.secondlife.entity.Shipment;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.FundReconciliationStatus;
import com.secondlife.secondlife.enums.FundSourceAccountStatus;
import com.secondlife.secondlife.enums.FundSourceAccountType;
import com.secondlife.secondlife.enums.FundSourcePurpose;
import com.secondlife.secondlife.enums.FundSourceTransactionType;
import com.secondlife.secondlife.enums.LalamovePaymentModel;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.repository.LalamovePaymentAllocationRepository;
import com.secondlife.secondlife.repository.LalamovePaymentRepository;
import com.secondlife.secondlife.repository.PlatformFundSourceAccountRepository;
import com.secondlife.secondlife.repository.ShipmentRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.AdminLalamoveExpenseService;
import com.secondlife.secondlife.service.FundSourceService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminLalamoveExpenseServiceImpl implements AdminLalamoveExpenseService {

    private static final Logger log = LoggerFactory.getLogger(AdminLalamoveExpenseServiceImpl.class);
    private static final String DEFAULT_LALAMOVE_SOURCE_CODE = "SL-LALAMOVE-PAY";
    private static final Set<String> EXCLUDED_SHIPMENT_STATUSES =
            Set.of("CANCELLED", "CANCELED", "FAILED", "REJECTED", "EXPIRED");
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final Instant MAX_INSTANT = Instant.parse("9999-12-31T23:59:59Z");
    private static final DateTimeFormatter CODE_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);
    private static final String PAYMENT_MODEL_NOTE =
            "Chi phí vận chuyển phát sinh theo từng vận đơn Lalamove (actualFee/quotedFee) tách biệt với tiền thực chi ra ngân hàng (nạp ví trả trước PREPAID_TOPUP, thanh toán theo chuyến PER_TRIP hoặc hóa đơn INVOICE). Tiền chưa phân bổ thể hiện số dư trả trước Lalamove chưa gán vận đơn.";

    private final ShipmentRepository shipmentRepository;
    private final LalamovePaymentRepository lalamovePaymentRepository;
    private final LalamovePaymentAllocationRepository allocationRepository;
    private final PlatformFundSourceAccountRepository accountRepository;
    private final UserRepository userRepository;
    private final FundSourceService fundSourceService;
    private final LalamoveProperties lalamoveProperties;

    @Override
    @Transactional(readOnly = true)
    public LalamoveExpenseSummaryResponse getLalamoveExpenseSummary(Instant from, Instant to) {
        Instant effectiveFrom = from != null ? from : Instant.EPOCH;
        Instant effectiveTo = to != null ? to : MAX_INSTANT;
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new BadRequestException("Thời gian bắt đầu không được sau thời gian kết thúc");
        }

        BigDecimal totalRecordedShippingExpense = scaleMoney(
                shipmentRepository.sumLalamoveEffectiveFeeInRange(effectiveFrom, effectiveTo));
        BigDecimal totalActualLalamovePaid = scaleMoney(
                lalamovePaymentRepository.sumRecordedAmountInRange(effectiveFrom, effectiveTo));
        BigDecimal totalAllocatedToShipments = scaleMoney(
                allocationRepository.sumAllocatedInPaymentRange(effectiveFrom, effectiveTo));
        BigDecimal totalUnpaidShippingExpense = scaleMoney(
                totalRecordedShippingExpense.subtract(totalAllocatedToShipments).max(ZERO));
        BigDecimal unallocatedPrepaidAmount = scaleMoney(
                totalActualLalamovePaid.subtract(totalAllocatedToShipments).max(ZERO));
        long pendingReconciliationCount = lalamovePaymentRepository.countByReconciliationStatusInRange(
                FundReconciliationStatus.PENDING_RECONCILIATION, effectiveFrom, effectiveTo);

        return new LalamoveExpenseSummaryResponse(
                totalRecordedShippingExpense,
                totalActualLalamovePaid,
                totalAllocatedToShipments,
                totalUnpaidShippingExpense,
                unallocatedPrepaidAmount,
                pendingReconciliationCount,
                PAYMENT_MODEL_NOTE
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ShipmentExpenseItemResponse> getLalamoveShipments(String status,
                                                                  String leg,
                                                                  String paymentState,
                                                                  String q,
                                                                  Instant from,
                                                                  Instant to,
                                                                  Pageable pageable) {
        Instant effectiveFrom = from != null ? from : Instant.EPOCH;
        Instant effectiveTo = to != null ? to : MAX_INSTANT;
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new BadRequestException("Thời gian bắt đầu không được sau thời gian kết thúc");
        }

        Page<Shipment> page = shipmentRepository.searchLalamoveShipments(
                trimToNull(status), trimToNull(leg), trimToNull(q), effectiveFrom, effectiveTo, pageable);
        if (page.isEmpty()) {
            return Page.empty(pageable);
        }

        List<UUID> shipmentIds = page.getContent().stream().map(Shipment::getId).toList();
        List<LalamovePaymentAllocation> allocations = allocationRepository
                .findByShipmentIdInOrderByCreatedAtAsc(shipmentIds);

        Set<UUID> paymentIds = new HashSet<>();
        for (LalamovePaymentAllocation alloc : allocations) {
            paymentIds.add(alloc.getLalamovePaymentId());
        }
        Map<UUID, LalamovePayment> paymentsById = new HashMap<>();
        if (!paymentIds.isEmpty()) {
            for (LalamovePayment payment : lalamovePaymentRepository.findAllById(paymentIds)) {
                paymentsById.put(payment.getId(), payment);
            }
        }

        Map<UUID, BigDecimal> allocatedByShipment = new HashMap<>();
        Map<UUID, Set<String>> paymentCodesByShipment = new HashMap<>();
        for (LalamovePaymentAllocation alloc : allocations) {
            LalamovePayment payment = paymentsById.get(alloc.getLalamovePaymentId());
            if (payment == null || !"RECORDED".equalsIgnoreCase(payment.getStatus())) {
                continue;
            }
            allocatedByShipment.merge(alloc.getShipmentId(), scaleMoney(alloc.getAllocatedAmount()),
                    (a, b) -> scaleMoney(a.add(b)));
            paymentCodesByShipment.computeIfAbsent(alloc.getShipmentId(), k -> new LinkedHashSet<>())
                    .add(payment.getPaymentCode());
        }

        List<ShipmentExpenseItemResponse> items = new ArrayList<>();
        String stateFilter = trimToNull(paymentState);
        for (Shipment shipment : page.getContent()) {
            BigDecimal quotedFee = scaleMoney(shipment.getQuotedFee());
            BigDecimal actualFee = shipment.getActualFee() != null ? scaleMoney(shipment.getActualFee()) : null;
            BigDecimal effectiveFee = actualFee != null ? actualFee : quotedFee;
            BigDecimal allocatedPaid = allocatedByShipment.getOrDefault(shipment.getId(), ZERO);
            BigDecimal unpaid = scaleMoney(effectiveFee.subtract(allocatedPaid).max(ZERO));
            String resolvedState = resolvePaymentState(effectiveFee, allocatedPaid);

            if (stateFilter != null && !stateFilter.equalsIgnoreCase(resolvedState)) {
                continue;
            }
            List<String> codes = new ArrayList<>(paymentCodesByShipment.getOrDefault(shipment.getId(), Set.of()));
            items.add(new ShipmentExpenseItemResponse(
                    shipment.getId(),
                    shipment.getOrderId(),
                    shipment.getInspectionOrderId(),
                    shipment.getProvider(),
                    shipment.getLeg(),
                    shipment.getStatus(),
                    shipment.getProviderStatus(),
                    shipment.getOrderCode(),
                    shipment.getClientOrderCode(),
                    quotedFee,
                    actualFee,
                    effectiveFee,
                    allocatedPaid,
                    unpaid,
                    resolvedState,
                    codes,
                    shipment.getDeliveredAt(),
                    shipment.getCreatedAt()
            ));
        }

        long totalElements = stateFilter == null ? page.getTotalElements() : items.size();
        return new PageImpl<>(items, pageable, totalElements);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<LalamovePaymentResponse> getLalamovePayments(LalamovePaymentModel paymentModel,
                                                             UUID sourceAccountId,
                                                             Instant from,
                                                             Instant to,
                                                             Pageable pageable) {
        Instant effectiveFrom = from != null ? from : Instant.EPOCH;
        Instant effectiveTo = to != null ? to : MAX_INSTANT;
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new BadRequestException("Thời gian bắt đầu không được sau thời gian kết thúc");
        }

        Page<LalamovePayment> page = lalamovePaymentRepository.searchPayments(
                paymentModel, sourceAccountId, effectiveFrom, effectiveTo, pageable);
        if (page.isEmpty()) {
            return Page.empty(pageable);
        }

        List<UUID> paymentIds = page.getContent().stream().map(LalamovePayment::getId).toList();
        List<LalamovePaymentAllocation> allAllocations =
                allocationRepository.findByLalamovePaymentIdInOrderByCreatedAtAsc(paymentIds);

        Set<UUID> shipmentIds = new HashSet<>();
        Map<UUID, List<LalamovePaymentAllocation>> allocationsByPayment = new HashMap<>();
        for (LalamovePaymentAllocation alloc : allAllocations) {
            shipmentIds.add(alloc.getShipmentId());
            allocationsByPayment.computeIfAbsent(alloc.getLalamovePaymentId(), k -> new ArrayList<>()).add(alloc);
        }

        Map<UUID, Shipment> shipmentsById = new HashMap<>();
        if (!shipmentIds.isEmpty()) {
            for (Shipment shipment : shipmentRepository.findAllById(shipmentIds)) {
                shipmentsById.put(shipment.getId(), shipment);
            }
        }

        Set<UUID> actorIds = new HashSet<>();
        for (LalamovePayment payment : page.getContent()) {
            if (payment.getRecordedBy() != null) actorIds.add(payment.getRecordedBy());
        }
        Map<UUID, String> userNames = resolveUserNames(actorIds);

        return page.map(payment -> toPaymentResponse(
                payment,
                allocationsByPayment.getOrDefault(payment.getId(), List.of()),
                shipmentsById,
                userNames
        ));
    }

    @Override
    @Transactional
    public LalamovePaymentResponse recordLalamovePayment(LalamovePaymentCreateRequest request, UUID actorId) {
        PlatformFundSourceAccount sourceAccount = accountRepository.findById(request.sourceAccountId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản nguồn chi trả với mã: " + request.sourceAccountId()));
        if (sourceAccount.getStatus() != FundSourceAccountStatus.ACTIVE) {
            throw new BadRequestException("Tài khoản nguồn đang tạm ngưng hoạt động, không thể dùng để chi trả Lalamove");
        }
        if (sourceAccount.getPurpose() != FundSourcePurpose.OUTFLOW_ONLY
                && sourceAccount.getPurpose() != FundSourcePurpose.BOTH
                && sourceAccount.getPurpose() != FundSourcePurpose.OPERATING_RESERVE) {
            throw new BadRequestException("Tài khoản nguồn này không được phép dùng để chi tiền (OUTFLOW)");
        }

        BigDecimal paymentAmount = scaleMoney(request.amount());
        List<LalamoveAllocationItemRequest> allocationRequests =
                request.allocations() != null ? request.allocations() : List.of();
        Map<UUID, Shipment> validatedShipments = validateAllocations(allocationRequests, ZERO, paymentAmount, null);

        Instant paymentDate = request.paymentDate();
        String paymentCode = generatePaymentCode(paymentDate);

        LalamovePayment payment = new LalamovePayment();
        payment.setPaymentCode(paymentCode);
        payment.setPaymentModel(request.paymentModel());
        payment.setProviderName("LALAMOVE");
        payment.setProviderAccountLabel(trimToNull(request.providerAccountLabel()));
        payment.setSourceAccountId(sourceAccount.getId());
        payment.setSourceAccountCodeSnapshot(sourceAccount.getInternalCode());
        payment.setSourceBankNameSnapshot(sourceAccount.getBankName());
        payment.setSourceAccountNumberMasked(maskAccountNumber(sourceAccount.getAccountNumber()));
        payment.setSourceAccountHolderSnapshot(sourceAccount.getAccountHolderName());
        payment.setAmount(paymentAmount);
        payment.setCurrency("VND");
        payment.setExternalBankReference(trimToNull(request.externalBankReference()));
        payment.setInvoiceNumber(trimToNull(request.invoiceNumber()));
        payment.setPaymentDate(paymentDate);
        payment.setEvidenceUrl(trimToNull(request.evidenceUrl()));
        payment.setNote(trimToNull(request.note()));
        payment.setStatus("RECORDED");
        payment.setReconciliationStatus(FundReconciliationStatus.PENDING_RECONCILIATION);
        payment.setRecordedBy(actorId);

        LalamovePayment savedPayment = lalamovePaymentRepository.save(payment);

        UUID singleShipmentId = allocationRequests.size() == 1 ? allocationRequests.get(0).shipmentId() : null;
        UUID singleOrderId = singleShipmentId != null && validatedShipments.get(singleShipmentId) != null
                ? validatedShipments.get(singleShipmentId).getOrderId()
                : null;
        FundSourceTransactionType txType = request.paymentModel() == LalamovePaymentModel.PREPAID_TOPUP
                ? FundSourceTransactionType.LALAMOVE_TOPUP
                : FundSourceTransactionType.LALAMOVE_PAYMENT;

        FundSourceTransactionResponse fundTx = fundSourceService.recordLalamoveOutflow(
                savedPayment.getId(),
                savedPayment.getPaymentCode(),
                txType,
                sourceAccount.getId(),
                paymentAmount,
                savedPayment.getExternalBankReference(),
                buildFundDescription(savedPayment),
                savedPayment.getEvidenceUrl(),
                paymentDate,
                singleShipmentId,
                singleOrderId,
                actorId
        );

        savedPayment.setFundSourceTransactionId(fundTx.id());
        savedPayment = lalamovePaymentRepository.save(savedPayment);

        List<LalamovePaymentAllocation> savedAllocations = new ArrayList<>();
        for (LalamoveAllocationItemRequest item : allocationRequests) {
            Shipment shipment = validatedShipments.get(item.shipmentId());
            LalamovePaymentAllocation alloc = new LalamovePaymentAllocation();
            alloc.setLalamovePaymentId(savedPayment.getId());
            alloc.setShipmentId(item.shipmentId());
            alloc.setOrderId(shipment != null ? shipment.getOrderId() : null);
            alloc.setAllocatedAmount(scaleMoney(item.allocatedAmount()));
            alloc.setNote(trimToNull(item.note()));
            alloc.setCreatedBy(actorId);
            savedAllocations.add(allocationRepository.save(alloc));
        }

        Map<UUID, String> userNames = actorId == null ? Map.of() : resolveUserNames(Set.of(actorId));
        return toPaymentResponse(savedPayment, savedAllocations, validatedShipments, userNames);
    }

    @Override
    @Transactional
    public LalamovePaymentResponse allocateLalamovePayment(UUID paymentId,
                                                           LalamovePaymentAllocateRequest request,
                                                           UUID actorId) {
        LalamovePayment payment = lalamovePaymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chứng từ thanh toán Lalamove với mã: " + paymentId));
        if (!"RECORDED".equalsIgnoreCase(payment.getStatus())) {
            throw new ConflictException("Chỉ có thể phân bổ cho khoản thanh toán Lalamove ở trạng thái RECORDED");
        }

        BigDecimal alreadyAllocated = scaleMoney(allocationRepository.sumAllocatedByPaymentId(paymentId));
        Map<UUID, Shipment> validatedShipments = validateAllocations(
                request.allocations(), alreadyAllocated, scaleMoney(payment.getAmount()), paymentId);

        for (LalamoveAllocationItemRequest item : request.allocations()) {
            Shipment shipment = validatedShipments.get(item.shipmentId());
            LalamovePaymentAllocation alloc = new LalamovePaymentAllocation();
            alloc.setLalamovePaymentId(payment.getId());
            alloc.setShipmentId(item.shipmentId());
            alloc.setOrderId(shipment != null ? shipment.getOrderId() : null);
            alloc.setAllocatedAmount(scaleMoney(item.allocatedAmount()));
            alloc.setNote(trimToNull(item.note()));
            alloc.setCreatedBy(actorId);
            allocationRepository.save(alloc);
        }

        List<LalamovePaymentAllocation> allAllocations =
                allocationRepository.findByLalamovePaymentIdOrderByCreatedAtAsc(paymentId);
        Set<UUID> allShipmentIds = new HashSet<>();
        for (LalamovePaymentAllocation alloc : allAllocations) {
            allShipmentIds.add(alloc.getShipmentId());
        }
        Map<UUID, Shipment> shipmentsById = new HashMap<>(validatedShipments);
        if (!allShipmentIds.isEmpty()) {
            for (Shipment s : shipmentRepository.findAllById(allShipmentIds)) {
                shipmentsById.put(s.getId(), s);
            }
        }
        Map<UUID, String> userNames = payment.getRecordedBy() == null
                ? Map.of()
                : resolveUserNames(Set.of(payment.getRecordedBy()));
        return toPaymentResponse(payment, allAllocations, shipmentsById, userNames);
    }

    @Override
    @Transactional
    public LalamovePaymentResponse cancelLalamovePayment(UUID paymentId, String reason, UUID actorId) {
        LalamovePayment payment = lalamovePaymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chứng từ thanh toán Lalamove với mã: " + paymentId));
        if ("CANCELLED".equalsIgnoreCase(payment.getStatus())) {
            throw new ConflictException("Chứng từ thanh toán Lalamove đã bị hủy trước đó");
        }

        String effectiveReason = trimToNull(reason);
        if (effectiveReason == null) {
            effectiveReason = "Admin hủy chứng từ thanh toán Lalamove";
        }

        payment.setStatus("CANCELLED");
        payment.setReconciliationStatus(FundReconciliationStatus.REVERSED);
        LalamovePayment saved = lalamovePaymentRepository.save(payment);

        allocationRepository.deleteByLalamovePaymentId(paymentId);
        fundSourceService.cancelLalamoveOutflow(saved.getId(), actorId, effectiveReason);

        Map<UUID, String> userNames = saved.getRecordedBy() == null
                ? Map.of()
                : resolveUserNames(Set.of(saved.getRecordedBy()));
        return toPaymentResponse(saved, List.of(), Map.of(), userNames);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAutoPerTripPaymentIfAbsent(UUID shipmentId) {
        if (shipmentId == null || !lalamoveProperties.isAutoRecordPerTripPayment()) {
            return;
        }
        Shipment shipment = shipmentRepository.findById(shipmentId).orElse(null);
        if (shipment == null) {
            return;
        }
        if (!"LALAMOVE".equalsIgnoreCase(shipment.getProvider())
                || !"DELIVERED".equalsIgnoreCase(shipment.getStatus())
                || shipment.getCashPayerId() != null) {
            return;
        }

        BigDecimal effectiveFee = shipment.getActualFee() != null
                ? scaleMoney(shipment.getActualFee())
                : scaleMoney(shipment.getQuotedFee());
        if (effectiveFee.signum() <= 0) {
            return;
        }

        BigDecimal alreadyAllocated = scaleMoney(allocationRepository.sumAllocatedByShipmentId(shipmentId));
        if (alreadyAllocated.signum() > 0) {
            return;
        }

        PlatformFundSourceAccount sourceAccount = resolveAutoPerTripSourceAccount();
        if (sourceAccount == null) {
            log.warn("Skip auto PER_TRIP Lalamove payment for shipment {}: no active outflow fund source account found",
                    shipmentId);
            return;
        }

        Instant paymentDate = shipment.getDeliveredAt() != null ? shipment.getDeliveredAt() : Instant.now();
        String paymentCode = generatePaymentCode(paymentDate);
        String externalRef = buildAutoTripReference(shipment);

        LalamovePayment payment = new LalamovePayment();
        payment.setPaymentCode(paymentCode);
        payment.setPaymentModel(LalamovePaymentModel.PER_TRIP);
        payment.setProviderName("LALAMOVE");
        payment.setProviderAccountLabel("LALAMOVE_SANDBOX_CORP");
        payment.setSourceAccountId(sourceAccount.getId());
        payment.setSourceAccountCodeSnapshot(sourceAccount.getInternalCode());
        payment.setSourceBankNameSnapshot(sourceAccount.getBankName());
        payment.setSourceAccountNumberMasked(maskAccountNumber(sourceAccount.getAccountNumber()));
        payment.setSourceAccountHolderSnapshot(sourceAccount.getAccountHolderName());
        payment.setAmount(effectiveFee);
        payment.setCurrency("VND");
        payment.setExternalBankReference(externalRef);
        payment.setPaymentDate(paymentDate);
        payment.setNote("Tự động thanh toán cước Lalamove theo chuyến khi giao thành công (Sandbox)");
        payment.setStatus("RECORDED");
        payment.setReconciliationStatus(FundReconciliationStatus.RECONCILED);
        payment.setRecordedBy(null);

        LalamovePayment savedPayment = lalamovePaymentRepository.save(payment);

        FundSourceTransactionResponse fundTx = fundSourceService.recordLalamoveOutflow(
                savedPayment.getId(),
                savedPayment.getPaymentCode(),
                FundSourceTransactionType.LALAMOVE_PAYMENT,
                sourceAccount.getId(),
                effectiveFee,
                externalRef,
                buildFundDescription(savedPayment),
                null,
                paymentDate,
                shipment.getId(),
                shipment.getOrderId(),
                null,
                FundReconciliationStatus.RECONCILED
        );

        savedPayment.setFundSourceTransactionId(fundTx.id());
        lalamovePaymentRepository.save(savedPayment);

        LalamovePaymentAllocation alloc = new LalamovePaymentAllocation();
        alloc.setLalamovePaymentId(savedPayment.getId());
        alloc.setShipmentId(shipment.getId());
        alloc.setOrderId(shipment.getOrderId());
        alloc.setAllocatedAmount(effectiveFee);
        alloc.setNote("Phân bổ 1-1 tự động theo chuyến Lalamove Sandbox");
        alloc.setCreatedBy(null);
        allocationRepository.save(alloc);
    }

    private PlatformFundSourceAccount resolveAutoPerTripSourceAccount() {
        PlatformFundSourceAccount preferred = accountRepository
                .findByInternalCodeIgnoreCaseAndStatus(DEFAULT_LALAMOVE_SOURCE_CODE, FundSourceAccountStatus.ACTIVE)
                .filter(this::isOutflowCapable)
                .orElse(null);
        if (preferred != null) {
            return preferred;
        }
        List<PlatformFundSourceAccount> activeAccounts = accountRepository
                .findByStatusOrderByCreatedAtAsc(FundSourceAccountStatus.ACTIVE);
        PlatformFundSourceAccount firstPaymentOutflow = null;
        PlatformFundSourceAccount firstOutflow = null;
        for (PlatformFundSourceAccount candidate : activeAccounts) {
            if (!isOutflowCapable(candidate)) {
                continue;
            }
            if (firstOutflow == null) {
                firstOutflow = candidate;
            }
            if (candidate.getAccountType() == FundSourceAccountType.PAYMENT && firstPaymentOutflow == null) {
                firstPaymentOutflow = candidate;
            }
        }
        return firstPaymentOutflow != null ? firstPaymentOutflow : firstOutflow;
    }

    private boolean isOutflowCapable(PlatformFundSourceAccount account) {
        if (account == null || account.getStatus() != FundSourceAccountStatus.ACTIVE) {
            return false;
        }
        return account.getPurpose() == FundSourcePurpose.OUTFLOW_ONLY
                || account.getPurpose() == FundSourcePurpose.BOTH
                || account.getPurpose() == FundSourcePurpose.OPERATING_RESERVE;
    }

    private static String buildAutoTripReference(Shipment shipment) {
        String orderCode = trimToNull(shipment.getOrderCode());
        if (orderCode != null) {
            return "LLM-TRIP-" + orderCode;
        }
        String compactId = shipment.getId().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
        return "LLM-TRIP-" + compactId;
    }

    private Map<UUID, Shipment> validateAllocations(List<LalamoveAllocationItemRequest> items,
                                                    BigDecimal existingAllocated,
                                                    BigDecimal totalPaymentAmount,
                                                    UUID existingPaymentId) {
        if (items == null || items.isEmpty()) {
            return Map.of();
        }
        BigDecimal incomingTotal = ZERO;
        Set<UUID> seenShipmentIds = new HashSet<>();
        for (LalamoveAllocationItemRequest item : items) {
            if (!seenShipmentIds.add(item.shipmentId())) {
                throw new BadRequestException("Vận đơn bị trùng lặp trong danh sách phân bổ: " + item.shipmentId());
            }
            if (existingPaymentId != null
                    && allocationRepository.existsByLalamovePaymentIdAndShipmentId(existingPaymentId, item.shipmentId())) {
                throw new ConflictException("Vận đơn đã được phân bổ trên chứng từ thanh toán này: " + item.shipmentId());
            }
            BigDecimal allocAmount = scaleMoney(item.allocatedAmount());
            if (allocAmount.signum() <= 0) {
                throw new BadRequestException("Số tiền phân bổ phải lớn hơn 0");
            }
            incomingTotal = scaleMoney(incomingTotal.add(allocAmount));
        }

        if (existingAllocated.add(incomingTotal).compareTo(totalPaymentAmount) > 0) {
            throw new BadRequestException(String.format(
                    "Tổng số tiền phân bổ (%s) vượt quá số tiền thanh toán Lalamove (%s)",
                    scaleMoney(existingAllocated.add(incomingTotal)),
                    totalPaymentAmount
            ));
        }

        Map<UUID, Shipment> shipmentsById = new HashMap<>();
        for (Shipment shipment : shipmentRepository.findAllById(seenShipmentIds)) {
            shipmentsById.put(shipment.getId(), shipment);
        }
        for (LalamoveAllocationItemRequest item : items) {
            UUID shipmentId = item.shipmentId();
            Shipment shipment = shipmentsById.get(shipmentId);
            if (shipment == null) {
                throw new NotFoundException("Không tìm thấy vận đơn với mã: " + shipmentId);
            }
            if (!"LALAMOVE".equalsIgnoreCase(shipment.getProvider())) {
                throw new BadRequestException("Vận đơn không thuộc nhà vận chuyển Lalamove: " + shipmentId);
            }
            String shipmentStatus = shipment.getStatus() == null ? "" : shipment.getStatus().trim().toUpperCase(Locale.ROOT);
            if (EXCLUDED_SHIPMENT_STATUSES.contains(shipmentStatus)) {
                throw new BadRequestException("Không thể phân bổ cho vận đơn đã hủy hoặc thất bại: " + shipmentId);
            }
            if (shipment.getCashPayerId() != null) {
                throw new BadRequestException("Không thể phân bổ chi phí cho vận đơn người dùng tự thanh toán tiền mặt: " + shipmentId);
            }
            BigDecimal effectiveFee = shipment.getActualFee() != null
                    ? scaleMoney(shipment.getActualFee())
                    : scaleMoney(shipment.getQuotedFee());
            BigDecimal existingShipmentAllocated = scaleMoney(allocationRepository.sumAllocatedByShipmentId(shipmentId));
            BigDecimal allocAmount = scaleMoney(item.allocatedAmount());
            if (existingShipmentAllocated.add(allocAmount).compareTo(effectiveFee) > 0) {
                throw new BadRequestException(String.format(
                        "Tổng số tiền phân bổ cho vận đơn %s (%s) vượt quá cước phí thực tế (%s)",
                        shipmentId,
                        scaleMoney(existingShipmentAllocated.add(allocAmount)),
                        effectiveFee
                ));
            }
        }
        return shipmentsById;
    }

    private LalamovePaymentResponse toPaymentResponse(LalamovePayment payment,
                                                      List<LalamovePaymentAllocation> allocations,
                                                      Map<UUID, Shipment> shipmentsById,
                                                      Map<UUID, String> userNames) {
        BigDecimal allocatedTotal = ZERO;
        List<LalamovePaymentAllocationResponse> allocationResponses = new ArrayList<>(allocations.size());
        for (LalamovePaymentAllocation alloc : allocations) {
            BigDecimal amt = scaleMoney(alloc.getAllocatedAmount());
            allocatedTotal = scaleMoney(allocatedTotal.add(amt));
            Shipment shipment = shipmentsById.get(alloc.getShipmentId());
            allocationResponses.add(new LalamovePaymentAllocationResponse(
                    alloc.getId(),
                    alloc.getLalamovePaymentId(),
                    alloc.getShipmentId(),
                    alloc.getOrderId(),
                    shipment != null ? shipment.getOrderCode() : null,
                    shipment != null ? shipment.getClientOrderCode() : null,
                    amt,
                    alloc.getNote(),
                    alloc.getCreatedBy(),
                    alloc.getCreatedAt()
            ));
        }
        BigDecimal amount = scaleMoney(payment.getAmount());
        BigDecimal unallocated = scaleMoney(amount.subtract(allocatedTotal).max(ZERO));
        return new LalamovePaymentResponse(
                payment.getId(),
                payment.getPaymentCode(),
                payment.getPaymentModel(),
                payment.getProviderName(),
                payment.getProviderAccountLabel(),
                payment.getSourceAccountId(),
                payment.getSourceAccountCodeSnapshot(),
                payment.getSourceBankNameSnapshot(),
                payment.getSourceAccountNumberMasked(),
                payment.getSourceAccountHolderSnapshot(),
                amount,
                allocatedTotal,
                unallocated,
                payment.getCurrency(),
                payment.getExternalBankReference(),
                payment.getInvoiceNumber(),
                payment.getPaymentDate(),
                payment.getEvidenceUrl(),
                payment.getNote(),
                payment.getFundSourceTransactionId(),
                payment.getStatus(),
                payment.getReconciliationStatus(),
                payment.getRecordedBy(),
                payment.getRecordedBy() == null ? null : userNames.get(payment.getRecordedBy()),
                payment.getCreatedAt(),
                allocationResponses
        );
    }

    private Map<UUID, String> resolveUserNames(Set<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> names = new HashMap<>();
        for (User user : userRepository.findAllById(userIds)) {
            if (user != null && user.getId() != null) {
                String name = user.getProfile() != null && user.getProfile().getFullName() != null
                        && !user.getProfile().getFullName().isBlank()
                        ? user.getProfile().getFullName().trim()
                        : user.getEmail();
                names.put(user.getId(), name);
            }
        }
        return names;
    }

    private static String resolvePaymentState(BigDecimal effectiveFee, BigDecimal allocatedPaid) {
        if (allocatedPaid.signum() <= 0) {
            return "UNPAID";
        }
        if (effectiveFee.signum() > 0 && allocatedPaid.compareTo(effectiveFee) >= 0) {
            return "PAID";
        }
        return "PARTIALLY_PAID";
    }

    private static String buildFundDescription(LalamovePayment payment) {
        StringBuilder sb = new StringBuilder("Chi trả Lalamove (").append(payment.getPaymentModel()).append(") ");
        sb.append(payment.getPaymentCode());
        if (payment.getInvoiceNumber() != null) {
            sb.append(" - HĐ: ").append(payment.getInvoiceNumber());
        }
        if (payment.getNote() != null) {
            sb.append(" - ").append(payment.getNote());
        }
        return sb.toString();
    }

    private static String generatePaymentCode(Instant date) {
        String datePart = CODE_DATE_FORMAT.format(date != null ? date : Instant.now());
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        return "SLLM-" + datePart + "-" + randomPart;
    }

    private static String maskAccountNumber(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() <= 4) {
            return "****" + trimmed;
        }
        return "****" + trimmed.substring(trimmed.length() - 4);
    }

    private static BigDecimal scaleMoney(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }

    private static String trimToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

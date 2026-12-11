package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.request.LalamovePaymentAllocateRequest;
import com.secondlife.secondlife.dto.request.LalamovePaymentCreateRequest;
import com.secondlife.secondlife.dto.response.LalamoveExpenseSummaryResponse;
import com.secondlife.secondlife.dto.response.LalamovePaymentResponse;
import com.secondlife.secondlife.dto.response.ShipmentExpenseItemResponse;
import com.secondlife.secondlife.enums.LalamovePaymentModel;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.UUID;

public interface AdminLalamoveExpenseService {

    LalamoveExpenseSummaryResponse getLalamoveExpenseSummary(Instant from, Instant to);

    Page<ShipmentExpenseItemResponse> getLalamoveShipments(String status,
                                                           String leg,
                                                           String paymentState,
                                                           String q,
                                                           Instant from,
                                                           Instant to,
                                                           Pageable pageable);

    Page<LalamovePaymentResponse> getLalamovePayments(LalamovePaymentModel paymentModel,
                                                      UUID sourceAccountId,
                                                      Instant from,
                                                      Instant to,
                                                      Pageable pageable);

    LalamovePaymentResponse recordLalamovePayment(LalamovePaymentCreateRequest request, UUID actorId);

    LalamovePaymentResponse allocateLalamovePayment(UUID paymentId,
                                                    LalamovePaymentAllocateRequest request,
                                                    UUID actorId);

    LalamovePaymentResponse cancelLalamovePayment(UUID paymentId, String reason, UUID actorId);

    void recordAutoPerTripPaymentIfAbsent(UUID shipmentId);
}

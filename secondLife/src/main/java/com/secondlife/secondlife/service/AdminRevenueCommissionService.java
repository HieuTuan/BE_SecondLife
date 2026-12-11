package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.response.OrderCommissionItemResponse;
import com.secondlife.secondlife.dto.response.OtherRevenueItemResponse;
import com.secondlife.secondlife.dto.response.RevenueCommissionSummaryResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.UUID;

public interface AdminRevenueCommissionService {

    RevenueCommissionSummaryResponse getRevenueCommissionSummary(Instant from, Instant to);

    Page<OrderCommissionItemResponse> getOrderCommissionItems(Instant from,
                                                              Instant to,
                                                              UUID categoryId,
                                                              UUID sellerId,
                                                              UUID ruleId,
                                                              String q,
                                                              Pageable pageable);

    Page<OtherRevenueItemResponse> getOtherRevenueItems(String revenueType,
                                                        Instant from,
                                                        Instant to,
                                                        Pageable pageable);
}

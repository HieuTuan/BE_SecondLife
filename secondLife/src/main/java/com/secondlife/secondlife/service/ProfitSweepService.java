package com.secondlife.secondlife.service;

import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.dto.request.ProfitSweepCancelRequest;
import com.secondlife.secondlife.dto.request.ProfitSweepCreateRequest;
import com.secondlife.secondlife.dto.response.ProfitSweepResponse;
import com.secondlife.secondlife.dto.response.ProfitSweepSummaryResponse;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface ProfitSweepService {

    ProfitSweepSummaryResponse getSummary();

    PageResponse<ProfitSweepResponse> getSweeps(Pageable pageable);

    ProfitSweepResponse createSweep(ProfitSweepCreateRequest request, UUID adminId);

    ProfitSweepResponse cancelSweep(UUID id, ProfitSweepCancelRequest request, UUID adminId);
}

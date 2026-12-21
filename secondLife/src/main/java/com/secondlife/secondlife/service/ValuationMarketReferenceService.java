package com.secondlife.secondlife.service;

import com.secondlife.secondlife.dto.request.BulkImportValuationReferencesRequest;
import com.secondlife.secondlife.dto.request.UpsertValuationMarketReferenceRequest;
import com.secondlife.secondlife.dto.response.AdminValuationAuditLogResponse;
import com.secondlife.secondlife.dto.response.ValuationMarketReferenceResponse;
import com.secondlife.secondlife.enums.ValuationPricingRegime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

public interface ValuationMarketReferenceService {
    Page<ValuationMarketReferenceResponse> searchAdmin(
            UUID categoryId,
            UUID itemId,
            ValuationPricingRegime regime,
            boolean activeOnly,
            String q,
            Pageable pageable);

    ValuationMarketReferenceResponse create(UUID adminId, UpsertValuationMarketReferenceRequest request);

    ValuationMarketReferenceResponse update(UUID adminId, UUID id, UpsertValuationMarketReferenceRequest request);

    void delete(UUID id);

    List<ValuationMarketReferenceResponse> bulkImport(UUID adminId, BulkImportValuationReferencesRequest request);

    Page<AdminValuationAuditLogResponse> listAuditLogs(Pageable pageable);

    ValuationMarketReferenceResponse promoteAuditLogToReference(UUID adminId, UUID estimateId);
}

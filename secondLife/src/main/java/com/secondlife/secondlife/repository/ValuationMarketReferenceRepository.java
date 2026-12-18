package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.ValuationMarketReference;
import com.secondlife.secondlife.enums.ValuationPricingRegime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ValuationMarketReferenceRepository extends JpaRepository<ValuationMarketReference, UUID> {

    List<ValuationMarketReference> findByActiveTrueOrderByUpdatedAtDesc();

    @Query("""
            SELECT r FROM ValuationMarketReference r
            WHERE (:categoryId IS NULL OR r.categoryId = :categoryId)
              AND (:itemId IS NULL OR r.itemId = :itemId)
              AND (:regime IS NULL OR r.pricingRegime = :regime)
              AND (:activeOnly = FALSE OR r.active = TRUE)
              AND (:q IS NULL OR :q = ''
                   OR LOWER(COALESCE(r.brand, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(r.modelKeyword) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(r.searchKeywords, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(r.sourceName) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY r.updatedAt DESC
            """)
    Page<ValuationMarketReference> searchAdmin(
            @Param("categoryId") UUID categoryId,
            @Param("itemId") UUID itemId,
            @Param("regime") ValuationPricingRegime regime,
            @Param("activeOnly") boolean activeOnly,
            @Param("q") String q,
            Pageable pageable);
}

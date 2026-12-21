package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.response.AdminValuationAuditLogResponse;
import com.secondlife.secondlife.dto.response.ValuationMarketReferenceResponse;
import com.secondlife.secondlife.entity.AiPriceEstimate;
import com.secondlife.secondlife.entity.ValuationMarketReference;
import com.secondlife.secondlife.enums.ValuationPricingRegime;
import com.secondlife.secondlife.mapper.AiPriceEstimationMapper;
import com.secondlife.secondlife.repository.AiPriceEstimateRepository;
import com.secondlife.secondlife.repository.CategoryRepository;
import com.secondlife.secondlife.repository.ItemRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.ValuationMarketReferenceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ValuationMarketReferenceServiceImplTest {

    @Mock
    private ValuationMarketReferenceRepository referenceRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private ItemRepository itemRepository;
    @Mock
    private AiPriceEstimateRepository estimateRepository;
    @Mock
    private PostRepository postRepository;
    @Mock
    private AiPriceEstimationMapper aiPriceEstimationMapper;

    @InjectMocks
    private ValuationMarketReferenceServiceImpl service;

    @Test
    @SuppressWarnings("unchecked")
    void searchAdmin_WhenSeededReferencesHaveNullCategoryAndItem_ReturnsPageWithoutNpe() {
        ValuationMarketReference seeded = new ValuationMarketReference();
        seeded.setId(UUID.randomUUID());
        seeded.setBrand("Daikin");
        seeded.setModelKeyword("Inverter 1HP");
        seeded.setUsedPriceMin(new BigDecimal("4200000"));
        seeded.setUsedPriceMax(new BigDecimal("6800000"));
        seeded.setPricingRegime(ValuationPricingRegime.STANDARD_DEPRECIATION);
        seeded.setSourceName("Điện máy Xanh");
        seeded.setReferenceDate(LocalDate.now());
        seeded.setActive(true);
        seeded.setCreatedAt(Instant.now());
        seeded.setUpdatedAt(Instant.now());

        when(referenceRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(seeded)));

        Page<ValuationMarketReferenceResponse> result = service.searchAdmin(
                null, null, null, false, null, PageRequest.of(0, 50));

        assertEquals(1, result.getTotalElements());
        assertEquals("Daikin", result.getContent().get(0).brand());
        assertNull(result.getContent().get(0).categoryId());
        assertNull(result.getContent().get(0).itemId());
    }

    @Test
    void listAuditLogs_WhenListingIdIsNull_ReturnsPageWithoutNpe() {
        AiPriceEstimate estimate = new AiPriceEstimate();
        estimate.setId(UUID.randomUUID());
        estimate.setListingId(null);
        estimate.setCreatedAt(Instant.now());

        when(estimateRepository.findAllByOrderByCreatedAtDescIdDesc(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(estimate)));
        when(aiPriceEstimationMapper.parseEvidences(null)).thenReturn(List.of());

        Page<AdminValuationAuditLogResponse> result = service.listAuditLogs(PageRequest.of(0, 15));

        assertEquals(1, result.getTotalElements());
        assertNull(result.getContent().get(0).listingTitle());
    }
}

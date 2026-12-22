package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.response.ValuationEvidenceItemResponse;
import com.secondlife.secondlife.entity.AiValuationPolicy;
import com.secondlife.secondlife.entity.Item;
import com.secondlife.secondlife.entity.Order;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.entity.ValuationMarketReference;
import com.secondlife.secondlife.entity.ValuationWebGroundingCache;
import com.secondlife.secondlife.enums.ValuationPricingRegime;
import com.secondlife.secondlife.integration.ai.GoogleSearchPriceGroundingClient;
import com.secondlife.secondlife.integration.ai.OllamaWebSearchGroundingClient;
import com.secondlife.secondlife.integration.ai.SerperWebSearchGroundingClient;
import com.secondlife.secondlife.repository.ItemRepository;
import com.secondlife.secondlife.repository.OrderRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.ValuationMarketReferenceRepository;
import com.secondlife.secondlife.repository.ValuationWebGroundingCacheRepository;
import com.secondlife.secondlife.service.ValuationEvidenceRetrievalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ValuationEvidenceRetrievalServiceImplTest {

    @Mock private OrderRepository orderRepository;
    @Mock private PostRepository postRepository;
    @Mock private ItemRepository itemRepository;
    @Mock private ValuationMarketReferenceRepository referenceRepository;
    @Mock private ValuationWebGroundingCacheRepository webCacheRepository;
    @Mock private GoogleSearchPriceGroundingClient googleSearchClient;
    @Mock private OllamaWebSearchGroundingClient ollamaWebSearchClient;
    @Mock private SerperWebSearchGroundingClient serperWebSearchClient;

    private ValuationEvidenceRetrievalServiceImpl service;
    private ObjectMapper objectMapper;
    private AiValuationPolicy policy;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        service = new ValuationEvidenceRetrievalServiceImpl(
                orderRepository, postRepository, itemRepository, referenceRepository,
                webCacheRepository, googleSearchClient, ollamaWebSearchClient, serperWebSearchClient, objectMapper);
        policy = new AiValuationPolicy();
        policy.setMinComparableSamples(3);
        policy.setComparableLookbackDays(180);
        policy.setGoogleSearchGroundingEnabled(true);
        policy.setGoogleSearchCacheTtlHours(72);
        policy.setGoogleSearchDailyLimit(50);
        policy.setGoogleSearchTimeoutMs(8000);
    }

    @Test
    @DisplayName("Tier 1 filters extreme IQR outliers and skips Google Search when >= minComparableSamples")
    void tier1FiltersOutliersAndSkipsGoogleSearchWhenSufficient() {
        UUID itemId = UUID.randomUUID();
        Item item = new Item();
        item.setId(itemId);
        item.setName("Máy lạnh");
        item.setPricingRegime(ValuationPricingRegime.STANDARD_DEPRECIATION);
        when(itemRepository.findById(itemId)).thenReturn(Optional.of(item));

        Order o1 = completedOrder(itemId, "Daikin", "Máy lạnh Daikin Inverter 1HP", "5000000", 5);
        Order o2 = completedOrder(itemId, "Daikin", "Máy lạnh Daikin Inverter 1HP", "5200000", 15);
        Order o3 = completedOrder(itemId, "Daikin", "Máy lạnh Daikin Inverter 1HP", "5400000", 25);
        Order o4 = completedOrder(itemId, "Daikin", "Máy lạnh Daikin Inverter 1HP", "5100000", 35);
        Order outlier = completedOrder(itemId, "Daikin", "Máy lạnh Daikin Inverter 1HP", "50000000", 1);

        when(orderRepository.findCompletedComparablesByItem(any(), any(), any()))
                .thenReturn(List.of(o1, o2, o3, o4, outlier));
        when(postRepository.findComparableListingsByItem(any(), any(), any()))
                .thenReturn(List.of());
        when(referenceRepository.findByActiveTrueOrderByUpdatedAtDesc()).thenReturn(List.of());

        var query = new ValuationEvidenceRetrievalService.ValuationQuery(
                null, null, itemId, "Điện lạnh", "Máy lạnh", "Daikin", "Máy lạnh Daikin Inverter 1HP", "", "GOOD");
        var bundle = service.retrieve(query, policy);

        assertEquals(4, bundle.comparableCount()); // 50M outlier removed by IQR!
        assertTrue(bundle.comparableWeightedAnchor().compareTo(new BigDecimal("5500000")) < 0);
        verify(googleSearchClient, never()).searchMarketPrice(anyString(), anyInt());
    }

    @Test
    @DisplayName("Tier 2 exact Admin RAG match skips Google Search and adopts APPRECIATING_OR_COLLECTIBLE regime")
    void tier2ExactBenchmarkMatchSkipsWebAndAdoptsCollectibleRegime() {
        UUID itemId = UUID.randomUUID();
        Item item = new Item();
        item.setId(itemId);
        item.setName("Máy pha cà phê");
        item.setPricingRegime(ValuationPricingRegime.STANDARD_DEPRECIATION);
        when(itemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(orderRepository.findCompletedComparablesByItem(any(), any(), any())).thenReturn(List.of());
        when(postRepository.findComparableListingsByItem(any(), any(), any())).thenReturn(List.of());

        ValuationMarketReference ref = new ValuationMarketReference();
        ref.setId(UUID.randomUUID());
        ref.setItemId(itemId);
        ref.setBrand("La Pavoni");
        ref.setModelKeyword("Europiccola Vintage");
        ref.setSearchKeywords("la pavoni europiccola vintage espresso");
        ref.setUsedPriceMin(new BigDecimal("18000000"));
        ref.setUsedPriceMax(new BigDecimal("36000000"));
        ref.setPricingRegime(ValuationPricingRegime.APPRECIATING_OR_COLLECTIBLE);
        ref.setSourceName("Espresso Collectors");
        ref.setSourceUrl("https://www.lapavoni.com");
        ref.setActive(true);
        when(referenceRepository.findByActiveTrueOrderByUpdatedAtDesc()).thenReturn(List.of(ref));

        var query = new ValuationEvidenceRetrievalService.ValuationQuery(
                null, null, itemId, "Nhà bếp", "Máy pha cà phê", "La Pavoni", "La Pavoni Europiccola Vintage", "", "GOOD");
        var bundle = service.retrieve(query, policy);

        assertEquals(1, bundle.benchmarkCount());
        assertTrue(bundle.exactBenchmarkMatch());
        assertEquals(ValuationPricingRegime.APPRECIATING_OR_COLLECTIBLE, bundle.pricingRegime());
        verify(googleSearchClient, never()).searchMarketPrice(anyString(), anyInt());
    }

    @Test
    @DisplayName("Tier 3 hits DB Cache without calling live Google Search client")
    void tier3UsesDbCacheBeforeLiveCall() throws Exception {
        UUID itemId = UUID.randomUUID();
        when(itemRepository.findById(itemId)).thenReturn(Optional.empty());
        when(orderRepository.findCompletedComparablesByItem(any(), any(), any())).thenReturn(List.of());
        when(postRepository.findComparableListingsByItem(any(), any(), any())).thenReturn(List.of());
        when(referenceRepository.findByActiveTrueOrderByUpdatedAtDesc()).thenReturn(List.of());

        ValuationWebGroundingCache cache = new ValuationWebGroundingCache();
        cache.setCacheKey(itemId + "|sharp|may loc khong khi sharp");
        cache.setEstimatedMin(new BigDecimal("2000000"));
        cache.setEstimatedMax(new BigDecimal("3200000"));
        cache.setSourcesJson(objectMapper.writeValueAsString(List.of(
                ValuationEvidenceItemResponse.builder()
                        .sourceTier("WEB_GROUNDING")
                        .title("Giá máy lọc không khí Sharp")
                        .sourceName("Google Search Grounding")
                        .sourceUrl("https://example.com/sharp")
                        .build()
        )));
        cache.setExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
        when(webCacheRepository.findByCacheKey(anyString())).thenReturn(Optional.of(cache));

        var query = new ValuationEvidenceRetrievalService.ValuationQuery(
                null, null, itemId, "Gia dụng", "Máy lọc không khí", "Sharp", "Máy lọc không khí Sharp", "", "GOOD");
        var bundle = service.retrieve(query, policy);

        assertTrue(bundle.webCacheHit());
        assertEquals(1, bundle.webSourceCount());
        assertNotNull(bundle.combinedAnchorMedian());
        verify(googleSearchClient, never()).searchMarketPrice(anyString(), anyInt());
    }

    @Test
    @DisplayName("Tier 3 enforces daily quota guard and skips live call when limit reached")
    void tier3EnforcesDailyQuotaGuard() {
        UUID itemId = UUID.randomUUID();
        when(itemRepository.findById(itemId)).thenReturn(Optional.empty());
        when(orderRepository.findCompletedComparablesByItem(any(), any(), any())).thenReturn(List.of());
        when(postRepository.findComparableListingsByItem(any(), any(), any())).thenReturn(List.of());
        when(referenceRepository.findByActiveTrueOrderByUpdatedAtDesc()).thenReturn(List.of());
        when(webCacheRepository.findByCacheKey(anyString())).thenReturn(Optional.empty());
        when(webCacheRepository.countByFetchedAtAfter(any())).thenReturn(50L);

        var query = new ValuationEvidenceRetrievalService.ValuationQuery(
                null, null, itemId, "Gia dụng", "Đồ lạ", "RareBrand", "Rare Item XYZ", "", "GOOD");
        var bundle = service.retrieve(query, policy);

        assertFalse(bundle.webCacheHit());
        assertEquals(0, bundle.webSourceCount());
        assertEquals(0, bundle.totalEvidenceCount());
        verify(googleSearchClient, never()).searchMarketPrice(anyString(), anyInt());
    }

    @Test
    @DisplayName("Title-only filter blocks 3 same-brand 8kg completed orders for 15kg washer and invokes Tier 3")
    void titleOnlyFilterBlocksSameBrandMismatchedCapacityAndInvokesTier3() {
        UUID itemId = UUID.randomUUID();
        Item item = new Item();
        item.setId(itemId);
        item.setName("Máy giặt");
        item.setPricingRegime(ValuationPricingRegime.STANDARD_DEPRECIATION);
        when(itemRepository.findById(itemId)).thenReturn(Optional.of(item));

        Order o1 = completedOrder(itemId, "LG", "Máy giặt LG Inverter 8kg", "4200000", 5);
        Order o2 = completedOrder(itemId, "LG", "Máy giặt LG Inverter 8kg", "4400000", 12);
        Order o3 = completedOrder(itemId, "LG", "Máy giặt LG Inverter 8kg", "4300000", 20);

        when(orderRepository.findCompletedComparablesByItem(any(), any(), any())).thenReturn(List.of(o1, o2, o3));
        when(postRepository.findComparableListingsByItem(any(), any(), any())).thenReturn(List.of());
        when(referenceRepository.findByActiveTrueOrderByUpdatedAtDesc()).thenReturn(List.of());
        when(webCacheRepository.findByCacheKey(anyString())).thenReturn(Optional.empty());
        when(webCacheRepository.countByFetchedAtAfter(any())).thenReturn(0L);
        when(googleSearchClient.searchMarketPrice(anyString(), anyInt())).thenReturn(Optional.of(
                new GoogleSearchPriceGroundingClient.WebGroundingResult(
                        new BigDecimal("7500000"),
                        new BigDecimal("11500000"),
                        List.of(ValuationEvidenceItemResponse.builder()
                                .sourceTier("WEB_GROUNDING")
                                .title("Máy giặt LG 15kg cũ")
                                .sourceName("Google Search Grounding")
                                .sourceUrl("https://example.com/may-giat-lg-15kg")
                                .build()))));

        var query = new ValuationEvidenceRetrievalService.ValuationQuery(
                null, null, itemId, "Giặt giũ", "Máy giặt", "LG",
                "Máy giặt LG Inverter 15kg",
                "Trọng lượng máy 75kg vận chuyển Lalamove.",
                "GOOD");
        var bundle = service.retrieve(query, policy);

        assertEquals(0, bundle.comparableCount());
        assertFalse(bundle.tier1AnchorEligible());
        assertEquals(1, bundle.webSourceCount());
        assertEquals(new BigDecimal("9500000"), bundle.combinedAnchorMedian());
    }

    @Test
    @DisplayName("Option A: weak cross-brand ACTIVE listings do not pollute Tier 3 anchor and title-only ignores description/Lalamove")
    void optionAUses100PercentTier3WhenTier1OnlyHasWeakCrossBrandListings() {
        UUID itemId = UUID.randomUUID();
        Item item = new Item();
        item.setId(itemId);
        item.setName("Máy giặt");
        item.setPricingRegime(ValuationPricingRegime.STANDARD_DEPRECIATION);
        when(itemRepository.findById(itemId)).thenReturn(Optional.of(item));

        // Listing without kg in title, different brand, ACTIVE only -> matchWeight < 0.70 -> tier1AnchorEligible = false
        Post activeElectrolux = new Post();
        activeElectrolux.setId(UUID.randomUUID());
        activeElectrolux.setItemId(itemId);
        activeElectrolux.setBrand("Electrolux");
        activeElectrolux.setTitle("Máy giặt cửa ngang Electrolux Inverter tiết kiệm điện");
        activeElectrolux.setDescription("Trọng lượng 62kg Lalamove");
        activeElectrolux.setPrice(new BigDecimal("4200000"));
        activeElectrolux.setStatus("ACTIVE");
        activeElectrolux.setCreatedAt(Instant.now().minus(3, ChronoUnit.DAYS));

        when(orderRepository.findCompletedComparablesByItem(any(), any(), any())).thenReturn(List.of());
        when(postRepository.findComparableListingsByItem(any(), any(), any())).thenReturn(List.of(activeElectrolux));
        when(referenceRepository.findByActiveTrueOrderByUpdatedAtDesc()).thenReturn(List.of());
        when(webCacheRepository.findByCacheKey(anyString())).thenReturn(Optional.empty());
        when(webCacheRepository.countByFetchedAtAfter(any())).thenReturn(0L);
        when(googleSearchClient.searchMarketPrice(anyString(), anyInt())).thenReturn(Optional.of(
                new GoogleSearchPriceGroundingClient.WebGroundingResult(
                        new BigDecimal("7500000"),
                        new BigDecimal("11500000"),
                        List.of(ValuationEvidenceItemResponse.builder()
                                .sourceTier("WEB_GROUNDING")
                                .title("Máy giặt LG Inverter cao cấp")
                                .sourceName("Google Search Grounding")
                                .sourceUrl("https://example.com/lg-washer")
                                .build()))));

        var query = new ValuationEvidenceRetrievalService.ValuationQuery(
                null, null, itemId, "Giặt giũ", "Máy giặt", "LG",
                "Máy giặt LG Inverter cửa ngang",
                "Trọng lượng máy 75kg, đóng gói Lalamove.",
                "GOOD");
        var bundle = service.retrieve(query, policy);

        // Title-only extractor never scans description (returns EMPTY)
        assertTrue(ValuationEvidenceRetrievalServiceImpl.extractSpecProfile("Máy giặt", "Máy giặt LG Inverter cửa ngang").isEmpty());
        // Cross-brand ACTIVE listing is kept only as secondary reference, NOT eligible to anchor or blend
        assertEquals(1, bundle.comparableCount());
        assertEquals(0, bundle.strongComparableCount());
        assertFalse(bundle.tier1AnchorEligible());
        // Anchor is 100% Tier 3 (9.5M), NOT pulled down by the 4.2M Electrolux listing!
        assertEquals(new BigDecimal("9500000"), bundle.combinedAnchorMedian());
    }

    @Test
    @DisplayName("Title-only spec extractor matches compatible BTU/HP and rejects >30% explicit title contradictions")
    void titleOnlySpecExtractorMatchesCompatibleSpecsAndRejectsExplicitContradictions() {
        var washer8kg = ValuationEvidenceRetrievalServiceImpl.extractSpecProfile("Máy giặt", "Máy giặt 8kg");
        var washer9kg = ValuationEvidenceRetrievalServiceImpl.extractSpecProfile("Máy giặt", "Máy giặt 9kg");
        var washer15kg = ValuationEvidenceRetrievalServiceImpl.extractSpecProfile("Máy giặt", "Máy giặt 15kg");
        assertEquals(1.0, ValuationEvidenceRetrievalServiceImpl.computeSpecCompatibility(washer8kg, washer9kg));
        assertEquals(0.0, ValuationEvidenceRetrievalServiceImpl.computeSpecCompatibility(washer15kg, washer8kg));

        var acBtu = ValuationEvidenceRetrievalServiceImpl.extractSpecProfile("Máy lạnh", "Máy lạnh Daikin 9000 BTU");
        var ac1Hp = ValuationEvidenceRetrievalServiceImpl.extractSpecProfile("Máy lạnh", "Máy lạnh Daikin 1HP");
        var ac25Hp = ValuationEvidenceRetrievalServiceImpl.extractSpecProfile("Máy lạnh", "Máy lạnh Daikin 2.5HP");
        assertEquals(1.0, ValuationEvidenceRetrievalServiceImpl.computeSpecCompatibility(acBtu, ac1Hp));
        assertEquals(0.0, ValuationEvidenceRetrievalServiceImpl.computeSpecCompatibility(acBtu, ac25Hp));
    }

    @Test
    @DisplayName("Tier 3 falls back to Ollama Web Search when Google Search Grounding returns empty")
    void tier3FallsBackToOllamaWebSearchWhenGoogleSearchEmpty() {
        UUID itemId = UUID.randomUUID();
        Item item = new Item();
        item.setId(itemId);
        item.setName("Kệ Tivi");
        item.setPricingRegime(ValuationPricingRegime.STANDARD_DEPRECIATION);
        when(itemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(orderRepository.findCompletedComparablesByItem(any(), any(), any())).thenReturn(List.of());
        when(postRepository.findComparableListingsByItem(any(), any(), any())).thenReturn(List.of());
        when(referenceRepository.findByActiveTrueOrderByUpdatedAtDesc()).thenReturn(List.of());
        when(webCacheRepository.findByCacheKey(anyString())).thenReturn(Optional.empty());
        when(webCacheRepository.countByFetchedAtAfter(any())).thenReturn(0L);
        when(googleSearchClient.searchMarketPrice(anyString(), anyInt())).thenReturn(Optional.empty());
        when(ollamaWebSearchClient.searchMarketPrice(anyString(), anyInt()))
                .thenReturn(Optional.of(new GoogleSearchPriceGroundingClient.WebGroundingResult(
                        new BigDecimal("1200000"),
                        new BigDecimal("1600000"),
                        List.of(ValuationEvidenceItemResponse.builder()
                                .sourceTier("WEB_GROUNDING")
                                .title("Kệ tivi gỗ 1m5")
                                .referencePrice(new BigDecimal("1400000"))
                                .sourceName("Ollama Web Search")
                                .sourceUrl("https://example.vn/ke-tivi")
                                .build()))));

        var query = new ValuationEvidenceRetrievalService.ValuationQuery(
                null, null, itemId, "Phòng khách", "Kệ Tivi", null,
                "Kệ Tivi Hàng nhập khẩu bệt tối giản", "Gỗ MDF chống ẩm", "GOOD");
        var bundle = service.retrieve(query, policy);

        assertEquals(1, bundle.webSourceCount());
        assertEquals(new BigDecimal("1400000"), bundle.combinedAnchorMedian());
        verify(ollamaWebSearchClient).searchMarketPrice(anyString(), anyInt());
        verify(webCacheRepository).save(any(ValuationWebGroundingCache.class));
    }

    @Test
    @DisplayName("Tier 3 falls back to Serper Google Search when Google Grounding and Ollama Web Search return empty")
    void tier3FallsBackToSerperWhenGoogleAndOllamaEmpty() {
        UUID itemId = UUID.randomUUID();
        Item item = new Item();
        item.setId(itemId);
        item.setName("Kệ Tivi");
        item.setPricingRegime(ValuationPricingRegime.STANDARD_DEPRECIATION);
        when(itemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(orderRepository.findCompletedComparablesByItem(any(), any(), any())).thenReturn(List.of());
        when(postRepository.findComparableListingsByItem(any(), any(), any())).thenReturn(List.of());
        when(referenceRepository.findByActiveTrueOrderByUpdatedAtDesc()).thenReturn(List.of());
        when(webCacheRepository.findByCacheKey(anyString())).thenReturn(Optional.empty());
        when(webCacheRepository.countByFetchedAtAfter(any())).thenReturn(0L);
        when(googleSearchClient.searchMarketPrice(anyString(), anyInt())).thenReturn(Optional.empty());
        when(ollamaWebSearchClient.searchMarketPrice(anyString(), anyInt())).thenReturn(Optional.empty());
        when(serperWebSearchClient.searchMarketPrice(anyString(), anyInt()))
                .thenReturn(Optional.of(new GoogleSearchPriceGroundingClient.WebGroundingResult(
                        new BigDecimal("900000"),
                        new BigDecimal("1500000"),
                        List.of(ValuationEvidenceItemResponse.builder()
                                .sourceTier("WEB_GROUNDING")
                                .title("Thanh lý kệ tivi gỗ nhập khẩu")
                                .referencePrice(new BigDecimal("1200000"))
                                .sourceName("Google Search (Serper)")
                                .sourceUrl("https://example.vn/ke-tivi-serper")
                                .build()))));

        var query = new ValuationEvidenceRetrievalService.ValuationQuery(
                null, null, itemId, "Phòng khách", "Kệ Tivi", null,
                "Kệ Tivi Hàng nhập khẩu bệt tối giản", "Gỗ MDF chống ẩm", "GOOD");
        var bundle = service.retrieve(query, policy);

        assertEquals(1, bundle.webSourceCount());
        assertEquals(new BigDecimal("1200000"), bundle.combinedAnchorMedian());
        verify(ollamaWebSearchClient).searchMarketPrice(anyString(), anyInt());
        verify(serperWebSearchClient).searchMarketPrice(anyString(), anyInt());
        verify(webCacheRepository).save(any(ValuationWebGroundingCache.class));
    }

    private Order completedOrder(UUID itemId, String brand, String title, String price, long daysAgo) {
        Post p = new Post();
        p.setId(UUID.randomUUID());
        p.setItemId(itemId);
        p.setBrand(brand);
        p.setTitle(title);
        Order o = new Order();
        o.setId(UUID.randomUUID());
        o.setPost(p);
        o.setFinalPrice(new BigDecimal(price));
        o.setCreatedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS));
        return o;
    }
}

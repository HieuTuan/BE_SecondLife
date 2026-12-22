package com.secondlife.secondlife.integration.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SerperWebSearchGroundingClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("Synthesizes VND price range and preserves real Google Search URLs from Serper results")
    void searchMarketPrice_SynthesizesPriceAndPreservesRealGoogleUrls() {
        SerperWebSearchGroundingClient client = new SerperWebSearchGroundingClient(
                null, null, objectMapper, "test-serper-key", "", "gemini-3.5-flash-lite", "https://ollama.com", "gemma4:31b") {
            @Override
            protected List<SerperResult> executeSerperSearch(String searchQuery, int timeoutMs) {
                return List.of(
                        new SerperResult(
                                "Thanh lý kệ tivi mới nhập khẩu giá 790k",
                                "https://www.chotot.com/136437558.htm",
                                "Kệ tivi 3 tầng showroom 3 triệu, bán thanh lý 1.350k"),
                        new SerperResult(
                                "Kệ tivi gỗ hiện đại đã qua sử dụng",
                                "https://example.vn/ke-tivi-cu",
                                "Giá bán lại từ 900.000đ đến 1.500.000đ")
                );
            }

            @Override
            protected String invokeSynthesisModel(String systemPrompt, String userPrompt) {
                return "{\"usedPriceMin\": 800000, \"usedPriceMax\": 1500000, \"summary\": \"Giá kệ tivi cũ 800k-1.5tr\"}";
            }
        };

        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> result =
                client.searchMarketPrice("Kệ Tivi Hàng nhập khẩu bệt tối giản", 8000);

        assertTrue(result.isPresent());
        assertEquals(new BigDecimal("800000"), result.get().estimatedMin());
        assertEquals(new BigDecimal("1500000"), result.get().estimatedMax());
        assertEquals(2, result.get().sources().size());
        assertEquals("Google Search · chotot.com", result.get().sources().get(0).sourceName());
        assertEquals("https://www.chotot.com/136437558.htm", result.get().sources().get(0).sourceUrl());
        assertEquals("WEB_GROUNDING", result.get().sources().get(0).sourceTier());
        assertFalse(client.isCircuitOpen());
    }

    @Test
    @DisplayName("Opens circuit breaker when Serper returns 403/429 quota or auth error")
    void searchMarketPrice_TripsCircuitBreakerOnQuotaError() {
        SerperWebSearchGroundingClient client = new SerperWebSearchGroundingClient(
                null, null, objectMapper, "test-serper-key", "", "gemini-3.5-flash-lite", "https://ollama.com", "gemma4:31b") {
            @Override
            protected List<SerperResult> executeSerperSearch(String searchQuery, int timeoutMs) {
                throw new RuntimeException("HTTP 429 from Serper API: Not enough credits");
            }
        };

        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> result =
                client.searchMarketPrice("Kệ Tivi", 8000);

        assertTrue(result.isEmpty());
        assertTrue(client.isCircuitOpen());
    }

    @Test
    @DisplayName("Excludes Facebook/social URLs and unpriced listings while keeping Google redirect links to retail/classifieds")
    void searchMarketPrice_FiltersOutFacebookAndUnpricedListings() {
        SerperWebSearchGroundingClient client = new SerperWebSearchGroundingClient(
                null, null, objectMapper, "test-serper-key", "", "gemini-3.5-flash-lite", "https://ollama.com", "gemma4:31b") {
            @Override
            protected List<SerperResult> executeSerperSearch(String searchQuery, int timeoutMs) {
                assertTrue(searchQuery.contains("-site:facebook.com"));
                assertFalse(searchQuery.contains("VND"));
                return List.of(
                        new SerperResult(
                                "Chợ Lạng Sơn - bán máy giặt LG 11kg 6 triệu",
                                "https://www.facebook.com/groups/123/posts/456/",
                                "Bán nhanh 6 triệu"),
                        new SerperResult(
                                "Tư vấn chọn mua máy giặt LG 4K tiết kiệm điện",
                                "https://dienmayxanh.com/kinh-nghiem-hay/tu-van-may-giat-lg",
                                "Hướng dẫn chọn máy giặt Inverter 11kg không công bố giá bán"),
                        new SerperResult(
                                "Máy giặt cũ LG 11kg Inverter - Điện Lạnh Ánh Dương",
                                "https://dienlanhanhduong.net/may-giat-cu-lg.html",
                                "Máy giặt LG cũ inverter mới 95%. Giá: 5.800.000 VNĐ"),
                        new SerperResult(
                                "Máy giặt LG cũ chính hãng - Chợ Tốt",
                                "https://www.chotot.com/mua-ban-may-giat-lg-sdwa4",
                                "Máy giặt LG 11kg cửa ngang giá 6.200.000 đ"),
                        new SerperResult(
                                "Máy giặt LG đã sử dụng - Điện Máy Xanh",
                                "https://www.google.com/goto?url=CAES123",
                                "Giá máy giặt LG cũ khoảng 5.500.000₫")
                );
            }

            @Override
            protected String invokeSynthesisModel(String systemPrompt, String userPrompt) {
                assertFalse(userPrompt.contains("facebook.com"));
                assertFalse(userPrompt.contains("kinh-nghiem-hay"));
                assertTrue(userPrompt.contains("google.com/goto"));
                return "{\"usedPriceMin\": 5500000, \"usedPriceMax\": 6200000, \"usedSourceIndices\": [1, 2, 3], \"summary\": \"ok\"}";
            }
        };

        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> result =
                client.searchMarketPrice("Máy giặt LG 11kg Inverter", 8000);

        assertTrue(result.isPresent());
        assertEquals(3, result.get().sources().size());
        assertTrue(result.get().sources().stream()
                .noneMatch(s -> s.sourceUrl().contains("facebook.com")));
        assertEquals("https://dienlanhanhduong.net/may-giat-cu-lg.html", result.get().sources().get(0).sourceUrl());
        assertEquals("https://www.chotot.com/mua-ban-may-giat-lg-sdwa4", result.get().sources().get(1).sourceUrl());
    }

    @Test
    @DisplayName("Prioritizes specific product pages over category listings and formats matched model + original price transparently")
    void searchMarketPrice_PrioritizesSpecificPagesAndFormatsMatchedModelNote() {
        SerperWebSearchGroundingClient client = new SerperWebSearchGroundingClient(
                null, null, objectMapper, "test-serper-key", "", "gemini-3.5-flash-lite", "https://ollama.com", "gemma4:31b") {
            @Override
            protected List<SerperResult> executeSerperSearch(String searchQuery, int timeoutMs) {
                return List.of(
                        new SerperResult(
                                "Máy giặt LG hiệu suất cao, tiết kiệm nước và điện năng",
                                "https://www.dienmayxanh.com/may-giat-lg",
                                "LG Inverter 11 Kg FX1411N5W giá 10.990.000₫"),
                        new SerperResult(
                                "Máy giặt LG Inverter 11 Kg FX1411N5W chính hãng",
                                "https://www.dienmayxanh.com/may-giat/lg-inverter-11-kg-fx1411n5w",
                                "Giá bán 10.990.000₫ bảo hành 2 năm")
                );
            }

            @Override
            protected String invokeSynthesisModel(String systemPrompt, String userPrompt) {
                // Specific product page must be sorted ahead of broad category listing (/may-giat-lg)
                int specificIdx = userPrompt.indexOf("lg-inverter-11-kg-fx1411n5w");
                int categoryIdx = userPrompt.indexOf("dienmayxanh.com/may-giat-lg\n");
                assertTrue(specificIdx > 0 && categoryIdx > specificIdx);
                return """
                        {
                          "usedPriceMin": 4396000,
                          "usedPriceMax": 8242500,
                          "citedSources": [
                            {
                              "index": 1,
                              "matchedModel": "LG Inverter 11 Kg FX1411N5W",
                              "priceType": "NEW",
                              "originalPriceVnd": 10990000
                            }
                          ],
                          "usedSourceIndices": [1],
                          "summary": "Quy đổi từ giá mới 10.990.000đ"
                        }
                        """;
            }
        };

        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> result =
                client.searchMarketPrice("Máy giặt LG Inverter 11kg", 8000);

        assertTrue(result.isPresent());
        assertEquals(1, result.get().sources().size());
        var source = result.get().sources().get(0);
        assertEquals("https://www.dienmayxanh.com/may-giat/lg-inverter-11-kg-fx1411n5w", source.sourceUrl());
        assertEquals("Google Search · dienmayxanh.com", source.sourceName());
        assertEquals("LG Inverter 11 Kg FX1411N5W — Giá mới tham chiếu: 10.990.000 đ (quy đổi cũ 40%–75%)", source.title());
    }

    @Test
    @DisplayName("Cross-verifies multiple distinct domains, deduplicates query words, and appends text fragment highlight to category links")
    void searchMarketPrice_ReturnsMultipleSourcesAndAppendsHighlightFragmentOnCategoryUrl() {
        SerperWebSearchGroundingClient client = new SerperWebSearchGroundingClient(
                null, null, objectMapper, "test-serper-key", "", "gemini-3.5-flash-lite", "https://ollama.com", "gemma4:31b") {
            @Override
            protected List<SerperResult> executeSerperSearch(String searchQuery, int timeoutMs) {
                // Deduplicated repeated "Máy giặt LG" without forcing "cũ"
                assertTrue(searchQuery.startsWith("giá Máy giặt LG Inverter 11kg -site:"));
                return List.of(
                        new SerperResult(
                                "Máy giặt LG hiệu suất cao - Điện Máy Xanh",
                                "https://www.dienmayxanh.com/may-giat-lg",
                                "LG Inverter 11 Kg FX1411N5W giá 10.990.000₫"),
                        new SerperResult(
                                "Máy giặt LG Inverter 11kg cũ - Điện Lạnh Ánh Dương",
                                "https://dienlanhanhduong.net/san-pham/may-giat-cu-lg-11kg.html",
                                "Máy giặt LG 11kg cũ đẹp 95% giá 5.900.000 đ"),
                        new SerperResult(
                                "Máy giặt LG 11kg chính hãng - Điện Máy Chợ Lớn",
                                "https://dienmaycholon.com/may-giat/may-giat-lg-inverter-11-kg-fx1411n5w",
                                "Giá bán 11.490.000₫")
                );
            }

            @Override
            protected String invokeSynthesisModel(String systemPrompt, String userPrompt) {
                return """
                        {
                          "usedPriceMin": 4500000,
                          "usedPriceMax": 8200000,
                          "citedSources": [
                            {"index": 1, "matchedModel": "LG 11kg cũ", "priceType": "USED", "originalPriceVnd": 5900000},
                            {"index": 2, "matchedModel": "LG Inverter 11 Kg FX1411N5W", "priceType": "NEW", "originalPriceVnd": 11490000},
                            {"index": 3, "matchedModel": "LG Inverter 11 Kg FX1411N5W", "priceType": "NEW", "originalPriceVnd": 10990000}
                          ],
                          "usedSourceIndices": [1, 2, 3],
                          "summary": "Đa nguồn từ 3 website"
                        }
                        """;
            }
        };

        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> result =
                client.searchMarketPrice("Máy giặt LG Máy giặt LG Inverter 11kg", 8000);

        assertTrue(result.isPresent());
        assertEquals(3, result.get().sources().size());
        // Source 1: specific used listing with exact used price
        assertEquals("Google Search · dienlanhanhduong.net", result.get().sources().get(0).sourceName());
        assertEquals(new BigDecimal("5900000"), result.get().sources().get(0).referencePrice());
        // Source 2: specific retail product page
        assertEquals("Google Search · dienmaycholon.com", result.get().sources().get(1).sourceName());
        // Source 3: category page gets #:~:text= highlight fragment
        assertTrue(result.get().sources().get(2).sourceUrl()
                .startsWith("https://www.dienmayxanh.com/may-giat-lg#:~:text="));
    }
}

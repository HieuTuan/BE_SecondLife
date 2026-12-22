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

class OllamaWebSearchGroundingClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("Synthesizes VND price range and preserves real URLs from Ollama Web Search snippets")
    void searchMarketPrice_SynthesizesPriceAndPreservesRealUrls() {
        OllamaWebSearchGroundingClient client = new OllamaWebSearchGroundingClient(
                null, objectMapper, "https://ollama.com", "", "test-ollama-key", "gemma4:31b") {
            @Override
            protected List<WebSearchSnippet> executeWebSearch(String searchQuery, int timeoutMs) {
                return List.of(
                        new WebSearchSnippet(
                                "Kệ tivi gỗ 1m5 hiện đại cũ",
                                "https://www.chotot.com/136437558.htm",
                                "Bán kệ tivi gỗ 1m5 đã qua sử dụng giá 1.250.000đ tại TP.HCM"),
                        new WebSearchSnippet(
                                "Kệ tivi phòng khách thanh lý",
                                "https://example.vn/ke-tivi-cu",
                                "Thanh lý kệ tivi bệt tối giản giá 1.500.000 VND")
                );
            }

            @Override
            protected String invokeSynthesisModel(String systemPrompt, String userPrompt) {
                return "{\"usedPriceMin\": 1200000, \"usedPriceMax\": 1500000, \"summary\": \"Giá kệ tivi cũ 1.2-1.5 triệu\"}";
            }
        };

        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> result =
                client.searchMarketPrice("Kệ Tivi Hàng nhập khẩu bệt tối giản", 5000);

        assertTrue(result.isPresent());
        assertEquals(new BigDecimal("1200000"), result.get().estimatedMin());
        assertEquals(new BigDecimal("1500000"), result.get().estimatedMax());
        assertEquals(2, result.get().sources().size());
        assertEquals("Ollama Web Search", result.get().sources().get(0).sourceName());
        assertEquals("https://www.chotot.com/136437558.htm", result.get().sources().get(0).sourceUrl());
        assertEquals("WEB_GROUNDING", result.get().sources().get(0).sourceTier());
        assertFalse(client.isCircuitOpen());
    }

    @Test
    @DisplayName("Opens circuit breaker for 15 minutes when Ollama Web Search returns 402/429")
    void searchMarketPrice_TripsCircuitBreakerOn402Or429() {
        OllamaWebSearchGroundingClient client = new OllamaWebSearchGroundingClient(
                null, objectMapper, "https://ollama.com", "", "test-ollama-key", "gemma4:31b") {
            @Override
            protected List<WebSearchSnippet> executeWebSearch(String searchQuery, int timeoutMs) {
                throw new RuntimeException("HTTP 402 from Ollama Web Search: Payment Required");
            }
        };

        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> result =
                client.searchMarketPrice("Kệ Tivi", 5000);

        assertTrue(result.isEmpty());
        assertTrue(client.isCircuitOpen());
    }
}

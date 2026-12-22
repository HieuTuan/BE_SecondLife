package com.secondlife.secondlife.integration.ai;

import com.google.genai.Client;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GoogleSearchPriceGroundingClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parsePositiveVnd_SupportsNumbersAndFormattedStrings() throws Exception {
        JsonNode json = objectMapper.readTree("""
                {
                  "num": 1850000,
                  "formatted": "1.250.000 VND",
                  "comma": "2,400,000",
                  "neg": -500000,
                  "negStr": "-500.000",
                  "huge": 99000000000,
                  "nullVal": null
                }
                """);

        assertEquals(new BigDecimal("1850000"), GoogleSearchPriceGroundingClient.parsePositiveVnd(json.get("num")));
        assertEquals(new BigDecimal("1250000"), GoogleSearchPriceGroundingClient.parsePositiveVnd(json.get("formatted")));
        assertEquals(new BigDecimal("2400000"), GoogleSearchPriceGroundingClient.parsePositiveVnd(json.get("comma")));
        assertNull(GoogleSearchPriceGroundingClient.parsePositiveVnd(json.get("neg")));
        assertNull(GoogleSearchPriceGroundingClient.parsePositiveVnd(json.get("negStr")));
        assertNull(GoogleSearchPriceGroundingClient.parsePositiveVnd(json.get("huge")));
        assertNull(GoogleSearchPriceGroundingClient.parsePositiveVnd(json.get("nullVal")));
    }

    @Test
    void searchMarketPrice_FallsBackToSecondaryModelWhenPrimaryReturns404() {
        Client mockClient = Mockito.mock(Client.class);
        List<String> invokedModels = new CopyOnWriteArrayList<>();
        GenerateContentResponse mockResponse = mock(GenerateContentResponse.class);
        when(mockResponse.text()).thenReturn("{\"usedPriceMin\": \"1.200.000\", \"usedPriceMax\": \"2.400.000\", \"summary\": \"ok\"}");
        when(mockResponse.candidates()).thenReturn(Optional.empty());

        GoogleSearchPriceGroundingClient client = new GoogleSearchPriceGroundingClient(
                mockClient, objectMapper, "gemini-2.5-flash", "gemini-2.5-flash-lite") {
            @Override
            protected GenerateContentResponse invokeModel(String model, String prompt, GenerateContentConfig config) {
                invokedModels.add(model);
                if ("gemini-2.5-flash".equals(model)) {
                    throw new RuntimeException("404 NOT_FOUND: model gemini-2.5-flash not found");
                }
                return mockResponse;
            }
        };

        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> result =
                client.searchMarketPrice("Kệ Tivi Hàng nhập khẩu bệt tối giản", 15000);

        assertTrue(result.isPresent());
        assertEquals(List.of("gemini-2.5-flash", "gemini-2.5-flash-lite"), invokedModels);
        assertEquals(new BigDecimal("1200000"), result.get().estimatedMin());
        assertEquals(new BigDecimal("2400000"), result.get().estimatedMax());
        assertFalse(client.isCircuitOpen());
    }

    @Test
    void searchMarketPrice_FallsBackToGemini31FlashLiteWhenPrimaryHits429() {
        Client mockClient = Mockito.mock(Client.class);
        List<String> invokedModels = new CopyOnWriteArrayList<>();
        GenerateContentResponse mockResponse = mock(GenerateContentResponse.class);
        when(mockResponse.text()).thenReturn("{\"usedPriceMin\": \"1.200.000\", \"usedPriceMax\": \"2.400.000\", \"summary\": \"ok\"}");
        when(mockResponse.candidates()).thenReturn(Optional.empty());

        GoogleSearchPriceGroundingClient client = new GoogleSearchPriceGroundingClient(
                mockClient, objectMapper, "gemini-3.5-flash-lite", "gemini-3.1-flash-lite") {
            @Override
            protected GenerateContentResponse invokeModel(String model, String prompt, GenerateContentConfig config) {
                invokedModels.add(model);
                if ("gemini-3.5-flash-lite".equals(model)) {
                    throw new RuntimeException("429 RESOURCE_EXHAUSTED: quota exceeded on primary model");
                }
                return mockResponse;
            }
        };

        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> result =
                client.searchMarketPrice("Kệ Tivi Hàng nhập khẩu bệt tối giản", 15000);

        assertTrue(result.isPresent());
        assertEquals(List.of("gemini-3.5-flash-lite", "gemini-3.1-flash-lite"), invokedModels);
        assertEquals(new BigDecimal("1200000"), result.get().estimatedMin());
        assertEquals(new BigDecimal("2400000"), result.get().estimatedMax());
        assertFalse(client.isCircuitOpen());
    }

    @Test
    void searchMarketPrice_TripsCircuitBreakerWhenBothPrimaryAndBackupHit429() {
        Client mockClient = Mockito.mock(Client.class);
        List<String> invokedModels = new CopyOnWriteArrayList<>();
        GoogleSearchPriceGroundingClient client = new GoogleSearchPriceGroundingClient(
                mockClient, objectMapper, "gemini-3.5-flash-lite", "gemini-3.1-flash-lite") {
            @Override
            protected GenerateContentResponse invokeModel(String model, String prompt, GenerateContentConfig config) {
                invokedModels.add(model);
                throw new RuntimeException("429 RESOURCE_EXHAUSTED: quota exceeded");
            }
        };

        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> result =
                client.searchMarketPrice("Kệ Tivi", 15000);

        assertTrue(result.isEmpty());
        assertEquals(List.of("gemini-3.5-flash-lite", "gemini-3.1-flash-lite"), invokedModels);
        assertTrue(client.isCircuitOpen());
    }

    @Test
    void searchMarketPrice_GivesBackupFreshTimeoutAndSkipsPrimaryDuringCooldown() {
        Client mockClient = Mockito.mock(Client.class);
        List<String> invokedModels = new CopyOnWriteArrayList<>();
        GenerateContentResponse mockResponse = mock(GenerateContentResponse.class);
        when(mockResponse.text()).thenReturn("{\"usedPriceMin\": \"1.500.000\", \"usedPriceMax\": \"2.500.000\", \"summary\": \"ok\"}");
        when(mockResponse.candidates()).thenReturn(Optional.empty());

        GoogleSearchPriceGroundingClient client = new GoogleSearchPriceGroundingClient(
                mockClient, objectMapper, "gemini-3.5-flash-lite", "gemini-3.1-flash-lite") {
            @Override
            protected GenerateContentResponse invokeModel(String model, String prompt, GenerateContentConfig config) {
                invokedModels.add(model);
                try {
                    if ("gemini-3.5-flash-lite".equals(model)) {
                        Thread.sleep(1300);
                        throw new RuntimeException("429 RESOURCE_EXHAUSTED: quota exceeded");
                    }
                    Thread.sleep(1300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(e);
                }
                return mockResponse;
            }
        };

        // Combined duration is 2600ms > 2000ms timeout, so backup only succeeds if it gets its own fresh 2000ms budget
        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> first =
                client.searchMarketPrice("Kệ Tivi", 2000);
        assertTrue(first.isPresent());
        assertTrue(client.isPrimaryInCooldown());
        assertFalse(client.isCircuitOpen());
        assertEquals(List.of("gemini-3.5-flash-lite", "gemini-3.1-flash-lite"), invokedModels);

        // Second call must skip primary directly and invoke backup immediately
        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> second =
                client.searchMarketPrice("Kệ Tivi 2", 2000);
        assertTrue(second.isPresent());
        assertEquals(List.of("gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.1-flash-lite"), invokedModels);
    }
}

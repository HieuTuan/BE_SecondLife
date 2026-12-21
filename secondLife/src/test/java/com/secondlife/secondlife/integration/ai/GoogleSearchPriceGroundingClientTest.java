package com.secondlife.secondlife.integration.ai;

import com.google.genai.Client;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
        List<String> invokedModels = new ArrayList<>();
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
                client.searchMarketPrice("Kệ Tivi Hàng nhập khẩu bệt tối giản", 5000);

        assertTrue(result.isPresent());
        assertEquals(List.of("gemini-2.5-flash", "gemini-2.5-flash-lite"), invokedModels);
        assertEquals(new BigDecimal("1200000"), result.get().estimatedMin());
        assertEquals(new BigDecimal("2400000"), result.get().estimatedMax());
        assertFalse(client.isCircuitOpen());
    }

    @Test
    void searchMarketPrice_TripsCircuitBreakerOn429QuotaError() {
        Client mockClient = Mockito.mock(Client.class);
        GoogleSearchPriceGroundingClient client = new GoogleSearchPriceGroundingClient(
                mockClient, objectMapper, "gemini-2.5-flash", "gemini-2.5-flash-lite") {
            @Override
            protected GenerateContentResponse invokeModel(String model, String prompt, GenerateContentConfig config) {
                throw new RuntimeException("429 RESOURCE_EXHAUSTED: quota exceeded");
            }
        };

        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> result =
                client.searchMarketPrice("Kệ Tivi", 5000);

        assertTrue(result.isEmpty());
        assertTrue(client.isCircuitOpen());
    }
}

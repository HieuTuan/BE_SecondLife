package com.secondlife.secondlife.integration.ai;

import com.google.genai.Client;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.GoogleSearch;
import com.google.genai.types.GroundingChunk;
import com.google.genai.types.GroundingMetadata;
import com.google.genai.types.Tool;
import com.secondlife.secondlife.dto.response.ValuationEvidenceItemResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Component
public class GoogleSearchPriceGroundingClient {

    private static final Duration CIRCUIT_BREAKER_COOLDOWN = Duration.ofMinutes(15);

    private final Client googleGenAiClient;
    private final ObjectMapper objectMapper;
    private final String modelName;
    private final AtomicReference<Instant> circuitOpenUntil = new AtomicReference<>(null);

    @Autowired
    public GoogleSearchPriceGroundingClient(
            @Autowired(required = false) Client googleGenAiClient,
            ObjectMapper objectMapper,
            @Value("${spring.ai.google.genai.chat.options.model:gemini-2.5-flash}") String modelName) {
        this.googleGenAiClient = googleGenAiClient;
        this.objectMapper = objectMapper;
        this.modelName = modelName;
    }

    public boolean isCircuitOpen() {
        Instant until = circuitOpenUntil.get();
        return until != null && until.isAfter(Instant.now());
    }

    public void tripCircuitBreaker() {
        circuitOpenUntil.set(Instant.now().plus(CIRCUIT_BREAKER_COOLDOWN));
    }

    public void resetCircuitBreaker() {
        circuitOpenUntil.set(null);
    }

    public Optional<WebGroundingResult> searchMarketPrice(String queryText, int timeoutMs) {
        if (googleGenAiClient == null || queryText == null || queryText.isBlank()) {
            return Optional.empty();
        }
        if (isCircuitOpen()) {
            log.warn("Google Search Grounding circuit breaker is OPEN until {}; skipping live call", circuitOpenUntil.get());
            return Optional.empty();
        }

        int safeTimeout = Math.max(2000, Math.min(timeoutMs, 30000));
        try {
            return CompletableFuture.supplyAsync(() -> executeLiveSearch(queryText))
                    .get(safeTimeout, TimeUnit.MILLISECONDS);
        } catch (Exception ex) {
            String msg = ex.getMessage() == null ? "" : ex.getMessage();
            if (msg.contains("429") || msg.toLowerCase().contains("resource_exhausted")
                    || msg.toLowerCase().contains("rate limit") || msg.toLowerCase().contains("quota")) {
                log.warn("Google Search Grounding hit rate limit/quota; opening circuit breaker for 15 minutes");
                tripCircuitBreaker();
            } else {
                log.warn("Google Search Grounding timed out or failed safely: {}", msg);
            }
            return Optional.empty();
        }
    }

    private Optional<WebGroundingResult> executeLiveSearch(String queryText) {
        String prompt = """
                Tìm giá thị trường Việt Nam hiện tại (bằng VND) cho sản phẩm đồ cũ / đã qua sử dụng sau:
                "%s"
                Chỉ trả về JSON thuần (không markdown) gồm:
                {"usedPriceMin": <số VND>, "usedPriceMax": <số VND>, "summary": "<tóm tắt ngắn tiếng Việt>"}
                Nếu không tìm thấy giá đáng tin cậy, trả {"usedPriceMin": null, "usedPriceMax": null, "summary": "not_found"}.
                """.formatted(queryText.replace("\"", "'"));

        Tool googleSearchTool = Tool.builder()
                .googleSearch(GoogleSearch.builder().build())
                .build();

        GenerateContentConfig config = GenerateContentConfig.builder()
                .tools(List.of(googleSearchTool))
                .temperature(0.1f)
                .build();

        GenerateContentResponse response = googleGenAiClient.models.generateContent(modelName, prompt, config);
        if (response == null) {
            return Optional.empty();
        }

        String text = response.text();
        BigDecimal minPrice = null;
        BigDecimal maxPrice = null;
        if (text != null && !text.isBlank()) {
            String cleaned = text.trim();
            if (cleaned.startsWith("```")) {
                cleaned = cleaned.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
            }
            int firstBrace = cleaned.indexOf('{');
            int lastBrace = cleaned.lastIndexOf('}');
            if (firstBrace >= 0 && lastBrace > firstBrace) {
                cleaned = cleaned.substring(firstBrace, lastBrace + 1);
            }
            try {
                JsonNode node = objectMapper.readTree(cleaned);
                minPrice = parsePositiveVnd(node.get("usedPriceMin"));
                maxPrice = parsePositiveVnd(node.get("usedPriceMax"));
                if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
                    BigDecimal tmp = minPrice;
                    minPrice = maxPrice;
                    maxPrice = tmp;
                }
            } catch (Exception ignored) {
                // Keep URL sources even if text JSON had extra commentary
            }
        }

        List<ValuationEvidenceItemResponse> sources = extractGroundingSources(response, minPrice, maxPrice);
        if (minPrice == null && maxPrice == null && sources.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new WebGroundingResult(minPrice, maxPrice, sources));
    }

    private List<ValuationEvidenceItemResponse> extractGroundingSources(
            GenerateContentResponse response,
            BigDecimal minPrice,
            BigDecimal maxPrice) {
        List<ValuationEvidenceItemResponse> items = new ArrayList<>();
        Set<String> seenUrls = new LinkedHashSet<>();
        Instant now = Instant.now();

        response.candidates().ifPresent(candidates -> {
            for (var candidate : candidates) {
                Optional<GroundingMetadata> metadataOpt = candidate.groundingMetadata();
                if (metadataOpt.isEmpty()) continue;
                metadataOpt.get().groundingChunks().ifPresent(chunks -> {
                    for (GroundingChunk chunk : chunks) {
                        chunk.web().ifPresent(web -> {
                            String uri = web.uri().orElse(null);
                            String title = web.title().orElse("Nguồn thị trường web");
                            if (uri != null && !uri.isBlank() && seenUrls.add(uri) && items.size() < 5) {
                                items.add(ValuationEvidenceItemResponse.builder()
                                        .sourceTier("WEB_GROUNDING")
                                        .title(title)
                                        .priceMin(minPrice)
                                        .priceMax(maxPrice)
                                        .referencePrice(minPrice != null && maxPrice != null
                                                ? minPrice.add(maxPrice).divide(BigDecimal.valueOf(2), 0, RoundingMode.HALF_UP)
                                                : (minPrice != null ? minPrice : maxPrice))
                                        .sourceName("Google Search Grounding")
                                        .sourceUrl(uri)
                                        .recordedAt(now)
                                        .similarityScore(0.75)
                                        .build());
                            }
                        });
                    }
                });
            }
        });

        if (items.isEmpty() && (minPrice != null || maxPrice != null)) {
            items.add(ValuationEvidenceItemResponse.builder()
                    .sourceTier("WEB_GROUNDING")
                    .title("Tổng hợp mặt bằng giá thị trường trực tuyến")
                    .priceMin(minPrice)
                    .priceMax(maxPrice)
                    .referencePrice(minPrice != null && maxPrice != null
                            ? minPrice.add(maxPrice).divide(BigDecimal.valueOf(2), 0, RoundingMode.HALF_UP)
                            : (minPrice != null ? minPrice : maxPrice))
                    .sourceName("Google Search Grounding")
                    .sourceUrl(null)
                    .recordedAt(now)
                    .similarityScore(0.70)
                    .build());
        }
        return items;
    }

    private BigDecimal parsePositiveVnd(JsonNode node) {
        if (node == null || node.isNull() || !node.isNumber()) {
            return null;
        }
        BigDecimal v = node.decimalValue();
        if (v.signum() <= 0 || v.compareTo(new BigDecimal("10000000000")) > 0) {
            return null;
        }
        return v.setScale(0, RoundingMode.HALF_UP);
    }

    public record WebGroundingResult(
            BigDecimal estimatedMin,
            BigDecimal estimatedMax,
            List<ValuationEvidenceItemResponse> sources
    ) {
    }
}

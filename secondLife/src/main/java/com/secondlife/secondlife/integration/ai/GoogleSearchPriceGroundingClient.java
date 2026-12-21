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
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Component
public class GoogleSearchPriceGroundingClient {

    private static final Duration CIRCUIT_BREAKER_COOLDOWN = Duration.ofMinutes(15);

    private final Client googleGenAiClient;
    private final ObjectMapper objectMapper;
    private final String primaryModelName;
    private final String fallbackModelName;
    private final AtomicReference<Instant> circuitOpenUntil = new AtomicReference<>(null);

    @Autowired
    public GoogleSearchPriceGroundingClient(
            @Autowired(required = false) Client googleGenAiClient,
            ObjectMapper objectMapper,
            @Value("${app.ai.valuation.grounding-model:gemini-2.5-flash}") String primaryModelName,
            @Value("${app.ai.valuation.grounding-fallback-model:gemini-2.5-flash-lite}") String fallbackModelName) {
        this.googleGenAiClient = googleGenAiClient;
        this.objectMapper = objectMapper;
        this.primaryModelName = normalizeModelName(primaryModelName, "gemini-2.5-flash");
        this.fallbackModelName = normalizeModelName(fallbackModelName, "gemini-2.5-flash-lite");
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
            return CompletableFuture.supplyAsync(() -> executeLiveSearchWithFallback(queryText))
                    .get(safeTimeout, TimeUnit.MILLISECONDS);
        } catch (Exception ex) {
            Throwable root = unwrap(ex);
            String msg = root.getMessage() == null ? "" : root.getMessage();
            if (isRateLimitOrQuotaError(msg)) {
                log.warn("Google Search Grounding hit rate limit/quota ({}); opening circuit breaker for 15 minutes", msg);
                tripCircuitBreaker();
            } else {
                log.warn("Google Search Grounding timed out or failed safely ({}): {}",
                        root.getClass().getSimpleName(), msg);
            }
            return Optional.empty();
        }
    }

    private Optional<WebGroundingResult> executeLiveSearchWithFallback(String queryText) {
        try {
            return executeLiveSearch(primaryModelName, queryText);
        } catch (RuntimeException primaryEx) {
            Throwable root = unwrap(primaryEx);
            String msg = root.getMessage() == null ? "" : root.getMessage();
            if (isRateLimitOrQuotaError(msg)) {
                throw primaryEx;
            }
            if (!fallbackModelName.equalsIgnoreCase(primaryModelName) && isModelUnavailableError(msg)) {
                log.warn("Google Search Grounding primary model '{}' unavailable ({}); retrying with fallback '{}'",
                        primaryModelName, msg, fallbackModelName);
                return executeLiveSearch(fallbackModelName, queryText);
            }
            throw primaryEx;
        }
    }

    protected GenerateContentResponse invokeModel(String model, String prompt, GenerateContentConfig config) {
        return googleGenAiClient.models.generateContent(model, prompt, config);
    }

    private Optional<WebGroundingResult> executeLiveSearch(String model, String queryText) {
        String prompt = """
                Tìm mặt bằng giá thị trường Việt Nam hiện tại (bằng VND) cho sản phẩm sau:
                "%s"
                Ưu tiên tìm giá giao dịch đồ cũ / đã qua sử dụng tại Việt Nam.
                Nếu sản phẩm ít tin rao đồ cũ nhưng có giá bán mới tham chiếu tại cửa hàng / sàn TMĐT Việt Nam, hãy ước lượng khoảng giá đồ cũ hợp lý từ mặt bằng giá mới đó (thường 40%% đến 75%% giá mới tùy loại sản phẩm).
                Chỉ trả về JSON thuần (không markdown, số nguyên VND không dấu chấm phẩy) gồm:
                {"usedPriceMin": <số nguyên VND>, "usedPriceMax": <số nguyên VND>, "summary": "<tóm tắt ngắn tiếng Việt>"}
                Chỉ trả {"usedPriceMin": null, "usedPriceMax": null, "summary": "not_found"} nếu hoàn toàn không tìm thấy nguồn giá tham chiếu nào tại Việt Nam.
                """.formatted(queryText.replace("\"", "'"));

        Tool googleSearchTool = Tool.builder()
                .googleSearch(GoogleSearch.builder().build())
                .build();

        GenerateContentConfig config = GenerateContentConfig.builder()
                .tools(List.of(googleSearchTool))
                .temperature(0.1f)
                .build();

        GenerateContentResponse response = invokeModel(model, prompt, config);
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

    static BigDecimal parsePositiveVnd(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        BigDecimal v = null;
        if (node.isNumber()) {
            v = node.decimalValue();
        } else if (node.isString()) {
            String raw = node.asText("").trim();
            if (!raw.isEmpty() && !raw.startsWith("-")) {
                String digitsOnly = raw.replaceAll("[^0-9]", "");
                if (!digitsOnly.isEmpty() && digitsOnly.length() <= 12) {
                    try {
                        v = new BigDecimal(digitsOnly);
                    } catch (NumberFormatException ignored) {
                        return null;
                    }
                }
            }
        }
        if (v == null || v.signum() <= 0 || v.compareTo(new BigDecimal("10000000000")) > 0) {
            return null;
        }
        return v.setScale(0, RoundingMode.HALF_UP);
    }

    private static boolean isRateLimitOrQuotaError(String msg) {
        String lower = msg.toLowerCase(Locale.ROOT);
        return lower.contains("429")
                || lower.contains("resource_exhausted")
                || lower.contains("rate limit")
                || lower.contains("quota");
    }

    private static boolean isModelUnavailableError(String msg) {
        String lower = msg.toLowerCase(Locale.ROOT);
        return lower.contains("404")
                || lower.contains("not_found")
                || lower.contains("not found")
                || lower.contains("not supported")
                || lower.contains("invalid_argument")
                || lower.contains("model");
    }

    private static Throwable unwrap(Throwable ex) {
        Throwable cur = ex;
        while ((cur instanceof ExecutionException || cur instanceof CompletionException) && cur.getCause() != null) {
            cur = cur.getCause();
        }
        return cur;
    }

    private static String normalizeModelName(String configured, String defaultModel) {
        if (configured == null || configured.isBlank()) {
            return defaultModel;
        }
        return configured.trim();
    }

    public record WebGroundingResult(
            BigDecimal estimatedMin,
            BigDecimal estimatedMax,
            List<ValuationEvidenceItemResponse> sources
    ) {
    }
}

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

import java.net.URI;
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
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

@Slf4j
@Component
public class GoogleSearchPriceGroundingClient {

    private static final Duration CIRCUIT_BREAKER_COOLDOWN = Duration.ofMinutes(15);
    private static final Set<String> BLOCKED_SOCIAL_DOMAINS = Set.of(
            "facebook.com", "fb.com", "fb.watch", "tiktok.com", "instagram.com",
            "youtube.com", "youtu.be", "threads.net", "pinterest.com", "x.com", "twitter.com"
    );
    private static final Pattern VND_PRICE_SIGNAL_PATTERN = Pattern.compile(
            "(?iu)(?:\\b\\d{1,3}(?:[.,]\\d{3}){1,2}(?:\\s*(?:₫|đ|vnđ|vnd))?(?![0-9a-zà-ỹ])"
                    + "|\\b\\d+(?:[.,]\\d+)?\\s*(?:triệu|trieu|tr|nghìn|nghin|ngàn|ngan)(?![a-zà-ỹ])"
                    + "|\\b(?:\\d{2,4}|\\d+[.,]\\d{1,3})\\s*k(?![a-zà-ỹ])"
                    + "|\\b\\d{5,9}\\s*(?:₫|đ|vnđ|vnd)(?![a-zà-ỹ]))"
    );

    private final Client googleGenAiClient;
    private final ObjectMapper objectMapper;
    private final String primaryModelName;
    private final String fallbackModelName;
    private final AtomicReference<Instant> circuitOpenUntil = new AtomicReference<>(null);
    private final AtomicReference<Instant> primaryCooldownUntil = new AtomicReference<>(null);

    @Autowired
    public GoogleSearchPriceGroundingClient(
            @Autowired(required = false) Client googleGenAiClient,
            ObjectMapper objectMapper,
            @Value("${app.ai.valuation.grounding-model:gemini-3.5-flash-lite}") String primaryModelName,
            @Value("${app.ai.valuation.grounding-fallback-model:gemini-3.1-flash-lite}") String fallbackModelName) {
        this.googleGenAiClient = googleGenAiClient;
        this.objectMapper = objectMapper;
        this.primaryModelName = normalizeModelName(primaryModelName, "gemini-3.5-flash-lite");
        this.fallbackModelName = normalizeModelName(fallbackModelName, "gemini-3.1-flash-lite");
    }

    public boolean isCircuitOpen() {
        Instant until = circuitOpenUntil.get();
        return until != null && until.isAfter(Instant.now());
    }

    public boolean isPrimaryInCooldown() {
        Instant until = primaryCooldownUntil.get();
        return until != null && until.isAfter(Instant.now());
    }

    public void tripCircuitBreaker() {
        circuitOpenUntil.set(Instant.now().plus(CIRCUIT_BREAKER_COOLDOWN));
    }

    public void resetCircuitBreaker() {
        circuitOpenUntil.set(null);
        primaryCooldownUntil.set(null);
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
        boolean hasDistinctFallback = !fallbackModelName.equalsIgnoreCase(primaryModelName);

        if (hasDistinctFallback && isPrimaryInCooldown()) {
            return invokeSingleModelSafely(fallbackModelName, queryText, safeTimeout, true);
        }

        try {
            return invokeModelWithTimeout(primaryModelName, queryText, safeTimeout);
        } catch (Exception primaryEx) {
            Throwable root = unwrap(primaryEx);
            String msg = root.getMessage() == null ? "" : root.getMessage();
            boolean rateLimited = isRateLimitOrQuotaError(msg);
            boolean unavailable = isModelUnavailableError(msg);
            boolean timedOut = root instanceof TimeoutException;

            if (hasDistinctFallback && (rateLimited || unavailable || timedOut)) {
                if (rateLimited || unavailable) {
                    primaryCooldownUntil.set(Instant.now().plus(CIRCUIT_BREAKER_COOLDOWN));
                }
                log.warn("Google Search Grounding primary model '{}' failed ({}: {}); retrying with backup model '{}' with fresh {}ms timeout",
                        primaryModelName, root.getClass().getSimpleName(), msg, fallbackModelName, safeTimeout);
                return invokeSingleModelSafely(fallbackModelName, queryText, safeTimeout, true);
            }

            if (rateLimited) {
                log.warn("Google Search Grounding hit rate limit/quota ({}); opening circuit breaker for 15 minutes", msg);
                tripCircuitBreaker();
            } else {
                log.warn("Google Search Grounding model '{}' timed out or failed safely ({}): {}",
                        primaryModelName, root.getClass().getSimpleName(), msg);
            }
            return Optional.empty();
        }
    }

    private Optional<WebGroundingResult> invokeSingleModelSafely(
            String model,
            String queryText,
            int safeTimeout,
            boolean tripGlobalOn429) {
        try {
            return invokeModelWithTimeout(model, queryText, safeTimeout);
        } catch (Exception ex) {
            Throwable root = unwrap(ex);
            String msg = root.getMessage() == null ? "" : root.getMessage();
            if (tripGlobalOn429 && isRateLimitOrQuotaError(msg)) {
                log.warn("Google Search Grounding backup model '{}' also hit rate limit/quota ({}); opening circuit breaker for 15 minutes",
                        model, msg);
                tripCircuitBreaker();
            } else {
                log.warn("Google Search Grounding model '{}' timed out or failed safely ({}): {}",
                        model, root.getClass().getSimpleName(), msg);
            }
            return Optional.empty();
        }
    }

    private Optional<WebGroundingResult> invokeModelWithTimeout(
            String model,
            String queryText,
            int safeTimeout) throws Exception {
        CompletableFuture<Optional<WebGroundingResult>> future =
                CompletableFuture.supplyAsync(() -> executeLiveSearch(model, queryText));
        try {
            return future.get(safeTimeout, TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeoutEx) {
            future.cancel(true);
            throw timeoutEx;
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
        log.info("Google Search Grounding succeeded with model '{}': min={}, max={}, sources={}",
                model, minPrice, maxPrice, sources.size());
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
                            if (uri != null && !uri.isBlank()
                                    && !isBlockedSocialOrOpaqueUrl(uri)
                                    && seenUrls.add(uri)
                                    && items.size() < 5) {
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

    public static boolean isBlockedSocialOrOpaqueUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        String trimmed = url.trim().toLowerCase(Locale.ROOT);
        try {
            String host = URI.create(url.trim()).getHost();
            if (host == null || host.isBlank()) {
                return false;
            }
            String lowerHost = host.toLowerCase(Locale.ROOT);
            for (String blocked : BLOCKED_SOCIAL_DOMAINS) {
                if (lowerHost.equals(blocked) || lowerHost.endsWith("." + blocked)) {
                    return true;
                }
            }
            return false;
        } catch (Exception ignored) {
            for (String blocked : BLOCKED_SOCIAL_DOMAINS) {
                if (trimmed.contains(blocked)) {
                    return true;
                }
            }
            return false;
        }
    }

    public static boolean containsVndPriceSignal(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        return VND_PRICE_SIGNAL_PATTERN.matcher(text).find();
    }

    public record WebGroundingResult(
            BigDecimal estimatedMin,
            BigDecimal estimatedMax,
            List<ValuationEvidenceItemResponse> sources
    ) {
    }
}

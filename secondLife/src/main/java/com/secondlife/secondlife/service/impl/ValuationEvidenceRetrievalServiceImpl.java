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
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class ValuationEvidenceRetrievalServiceImpl implements ValuationEvidenceRetrievalService {

    private static final TypeReference<List<ValuationEvidenceItemResponse>> EVIDENCE_LIST_TYPE =
            new TypeReference<>() {};
    private static final Pattern KG_PATTERN = Pattern.compile("(?<![a-z0-9])(\\d+(?:[.,]\\d+)?)\\s*(?:kg|ki|ky)(?![a-z0-9])");
    private static final Pattern HP_PATTERN = Pattern.compile("(?<![a-z0-9])(\\d+(?:[.,]\\d+)?)\\s*(?:hp|ngua)(?![a-z0-9])");
    private static final Pattern BTU_PATTERN = Pattern.compile("(?<![a-z0-9])(\\d{1,2}[.,]?\\d{3}|\\d{4,6})\\s*btu(?![a-z0-9])");
    private static final Pattern LITER_PATTERN = Pattern.compile("(?<![a-z0-9])(\\d+(?:[.,]\\d+)?)\\s*(?:lit|l)(?![a-z0-9])");
    private static final Pattern INCH_PATTERN = Pattern.compile("(?<![a-z0-9])(\\d+(?:[.,]\\d+)?)\\s*(?:inch|in|\")(?![a-z0-9])");

    private final OrderRepository orderRepository;
    private final PostRepository postRepository;
    private final ItemRepository itemRepository;
    private final ValuationMarketReferenceRepository referenceRepository;
    private final ValuationWebGroundingCacheRepository webCacheRepository;
    private final GoogleSearchPriceGroundingClient googleSearchClient;
    private final OllamaWebSearchGroundingClient ollamaWebSearchClient;
    private final SerperWebSearchGroundingClient serperWebSearchClient;
    private final ObjectMapper objectMapper;

    public ValuationEvidenceRetrievalServiceImpl(
            OrderRepository orderRepository,
            PostRepository postRepository,
            ItemRepository itemRepository,
            ValuationMarketReferenceRepository referenceRepository,
            ValuationWebGroundingCacheRepository webCacheRepository,
            GoogleSearchPriceGroundingClient googleSearchClient,
            ObjectMapper objectMapper) {
        this(orderRepository, postRepository, itemRepository, referenceRepository,
                webCacheRepository, googleSearchClient, null, null, objectMapper);
    }

    public ValuationEvidenceRetrievalServiceImpl(
            OrderRepository orderRepository,
            PostRepository postRepository,
            ItemRepository itemRepository,
            ValuationMarketReferenceRepository referenceRepository,
            ValuationWebGroundingCacheRepository webCacheRepository,
            GoogleSearchPriceGroundingClient googleSearchClient,
            OllamaWebSearchGroundingClient ollamaWebSearchClient,
            ObjectMapper objectMapper) {
        this(orderRepository, postRepository, itemRepository, referenceRepository,
                webCacheRepository, googleSearchClient, ollamaWebSearchClient, null, objectMapper);
    }

    @Autowired
    public ValuationEvidenceRetrievalServiceImpl(
            OrderRepository orderRepository,
            PostRepository postRepository,
            ItemRepository itemRepository,
            ValuationMarketReferenceRepository referenceRepository,
            ValuationWebGroundingCacheRepository webCacheRepository,
            GoogleSearchPriceGroundingClient googleSearchClient,
            @Autowired(required = false) OllamaWebSearchGroundingClient ollamaWebSearchClient,
            @Autowired(required = false) SerperWebSearchGroundingClient serperWebSearchClient,
            ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.postRepository = postRepository;
        this.itemRepository = itemRepository;
        this.referenceRepository = referenceRepository;
        this.webCacheRepository = webCacheRepository;
        this.googleSearchClient = googleSearchClient;
        this.ollamaWebSearchClient = ollamaWebSearchClient;
        this.serperWebSearchClient = serperWebSearchClient;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional
    public ValuationEvidenceBundle retrieve(ValuationQuery query, AiValuationPolicy policy) {
        Item item = query.itemId() == null ? null : itemRepository.findById(query.itemId()).orElse(null);
        ValuationPricingRegime regime = item != null && item.getPricingRegime() != null
                ? item.getPricingRegime()
                : ValuationPricingRegime.STANDARD_DEPRECIATION;
        BigDecimal annualDepRate = item != null && item.getAnnualDepreciationRate() != null
                ? item.getAnnualDepreciationRate()
                : policy.getDefaultAnnualDepreciationRate();

        Set<String> queryTokens = tokenize(joinParts(query.brand(), query.itemName(), query.title()));
        String normBrand = normalize(query.brand());
        String effectiveItemName = query.itemName() != null && !query.itemName().isBlank()
                ? query.itemName()
                : (item != null ? item.getName() : null);
        SpecProfile querySpec = extractSpecProfile(effectiveItemName, query.title());

        // --- TIER 1: Internal Comparable Sales RAG (Order COMPLETED + Post SOLD/ACTIVE) ---
        int lookbackDays = Math.max(14, policy.getComparableLookbackDays());
        Instant since = Instant.now().minus(lookbackDays, ChronoUnit.DAYS);
        double halfLifeDays = regime == ValuationPricingRegime.STANDARD_DEPRECIATION ? 90.0 : 45.0;
        double lambda = Math.log(2.0) / halfLifeDays;

        List<ComparableSample> rawSamples = collectTier1Samples(query, effectiveItemName, querySpec, since, normBrand, queryTokens, lambda);
        List<ComparableSample> filteredSamples = filterOutliersByIqr(rawSamples);
        int strongComparableCount = (int) filteredSamples.stream()
                .filter(s -> s.matchWeight() >= 0.70)
                .count();
        int completedComparableCount = (int) filteredSamples.stream().filter(ComparableSample::completedOrder).count();
        double maxComparableMatchWeight = filteredSamples.stream()
                .mapToDouble(ComparableSample::matchWeight)
                .max()
                .orElse(0.0);
        boolean tier1Sufficient = strongComparableCount >= Math.max(1, policy.getMinComparableSamples());
        boolean tier1StrongCompleted = completedComparableCount > 0 && maxComparableMatchWeight >= 0.75;
        boolean tier1AnchorEligible = tier1Sufficient || tier1StrongCompleted;

        BigDecimal compP25 = null;
        BigDecimal compMedian = null;
        BigDecimal compP75 = null;
        BigDecimal compWeightedAnchor = null;
        List<ValuationEvidenceItemResponse> allEvidences = new ArrayList<>();

        if (!filteredSamples.isEmpty()) {
            List<BigDecimal> sortedPrices = filteredSamples.stream()
                    .map(ComparableSample::price)
                    .sorted()
                    .toList();
            compP25 = percentile(sortedPrices, 0.25);
            compMedian = percentile(sortedPrices, 0.50);
            compP75 = percentile(sortedPrices, 0.75);
            compWeightedAnchor = weightedAverage(filteredSamples);

            filteredSamples.stream()
                    .sorted(Comparator.comparingDouble(ComparableSample::totalWeight).reversed())
                    .limit(5)
                    .forEach(s -> allEvidences.add(ValuationEvidenceItemResponse.builder()
                            .sourceTier("INTERNAL_COMPARABLE")
                            .title(s.title())
                            .priceMin(s.price())
                            .priceMax(s.price())
                            .referencePrice(s.price())
                            .sourceName(s.completedOrder() ? "Giao dịch hoàn tất nội sàn" : "Tin đăng tham khảo nội sàn")
                            .sourceUrl(null)
                            .recordedAt(s.recordedAt())
                            .similarityScore(round2(s.matchWeight()))
                            .build()));
        }

        // --- TIER 2: Admin Market Reference RAG Knowledge Base ---
        List<ScoredReference> matchedRefs = matchTier2References(query, normBrand, queryTokens);
        boolean exactBenchmarkMatch = matchedRefs.stream().anyMatch(r -> r.score() >= 0.75);

        BigDecimal benchMin = null;
        BigDecimal benchMax = null;
        BigDecimal newRetailPrice = null;
        if (!matchedRefs.isEmpty()) {
            // If matched benchmark declares APPRECIATING_OR_COLLECTIBLE or MARKET_INDEXED, respect more specific regime
            ValuationMarketReference topRef = matchedRefs.get(0).ref();
            if (regime == ValuationPricingRegime.STANDARD_DEPRECIATION
                    && topRef.getPricingRegime() != null
                    && topRef.getPricingRegime() != ValuationPricingRegime.STANDARD_DEPRECIATION
                    && matchedRefs.get(0).score() >= 0.60) {
                regime = topRef.getPricingRegime();
            }

            List<BigDecimal> mins = matchedRefs.stream().map(r -> r.ref().getUsedPriceMin()).sorted().toList();
            List<BigDecimal> maxs = matchedRefs.stream().map(r -> r.ref().getUsedPriceMax()).sorted().toList();
            benchMin = percentile(mins, 0.50);
            benchMax = percentile(maxs, 0.50);
            newRetailPrice = matchedRefs.stream()
                    .map(r -> r.ref().getNewRetailPrice())
                    .filter(p -> p != null && p.signum() > 0)
                    .findFirst()
                    .orElse(null);

            for (ScoredReference sr : matchedRefs.stream().limit(4).toList()) {
                ValuationMarketReference ref = sr.ref();
                BigDecimal mid = ref.getUsedPriceMin().add(ref.getUsedPriceMax())
                        .divide(BigDecimal.valueOf(2), 0, RoundingMode.HALF_UP);
                allEvidences.add(ValuationEvidenceItemResponse.builder()
                        .sourceTier("ADMIN_BENCHMARK")
                        .title(joinParts(ref.getBrand(), ref.getModelKeyword()))
                        .priceMin(ref.getUsedPriceMin())
                        .priceMax(ref.getUsedPriceMax())
                        .referencePrice(mid)
                        .sourceName(ref.getSourceName())
                        .sourceUrl(ref.getSourceUrl())
                        .recordedAt(ref.getReferenceDate() != null
                                ? ref.getReferenceDate().atStartOfDay().toInstant(ZoneOffset.UTC)
                                : ref.getUpdatedAt())
                        .similarityScore(round2(sr.score()))
                        .build());
            }
        }

        // --- TIER 3: Conditional Last-Resort Google Search Grounding (with 5-layer rate-limit defense) ---
        boolean needsTier3 = policy.isGoogleSearchGroundingEnabled()
                && !tier1AnchorEligible
                && !exactBenchmarkMatch;

        BigDecimal webMin = null;
        BigDecimal webMax = null;
        int webSourceCount = 0;
        boolean webCacheHit = false;

        if (needsTier3) {
            Tier3Outcome tier3 = resolveTier3WithCacheAndQuota(query, policy);
            webMin = tier3.min();
            webMax = tier3.max();
            webCacheHit = tier3.cacheHit();
            webSourceCount = tier3.sources().size();
            allEvidences.addAll(tier3.sources());
        }

        // --- Combine Anchors across available tiers (Option A: only eligible Tier 1 may anchor/blend) ---
        CombinedAnchor combined = combineAnchors(
                tier1Sufficient, tier1AnchorEligible,
                compP25, compWeightedAnchor, compP75,
                benchMin, benchMax,
                webMin, webMax);

        String summary = buildEvidenceSummary(
                filteredSamples.size(), matchedRefs.size(), webSourceCount,
                compP25, compP75, benchMin, benchMax, webMin, webMax, webCacheHit);

        String promptBlock = buildPromptGroundingBlock(
                regime, annualDepRate, querySpec,
                filteredSamples.size(), completedComparableCount, tier1AnchorEligible, policy.getMinComparableSamples(),
                compP25, compWeightedAnchor, compP75,
                matchedRefs.size(), benchMin, benchMax, newRetailPrice,
                webSourceCount, webMin, webMax, allEvidences);

        return new ValuationEvidenceBundle(
                regime,
                annualDepRate,
                filteredSamples.size(),
                strongComparableCount,
                completedComparableCount,
                round2(maxComparableMatchWeight),
                tier1AnchorEligible,
                matchedRefs.size(),
                webSourceCount,
                exactBenchmarkMatch,
                webCacheHit,
                compP25,
                compMedian,
                compP75,
                compWeightedAnchor,
                benchMin,
                benchMax,
                newRetailPrice,
                webMin,
                webMax,
                combined.min(),
                combined.median(),
                combined.max(),
                combined.crossTierSpreadRatio(),
                allEvidences,
                summary,
                promptBlock
        );
    }

    private List<ComparableSample> collectTier1Samples(
            ValuationQuery query,
            String effectiveItemName,
            SpecProfile querySpec,
            Instant since,
            String normBrand,
            Set<String> queryTokens,
            double lambda) {
        if (query.itemId() == null && query.categoryId() == null) {
            return List.of();
        }
        Map<UUID, ComparableSample> byPostId = new LinkedHashMap<>();
        Instant now = Instant.now();

        List<Order> completedOrders = query.itemId() != null
                ? orderRepository.findCompletedComparablesByItem(query.itemId(), since, PageRequest.of(0, 40))
                : orderRepository.findCompletedComparablesByCategory(query.categoryId(), since, PageRequest.of(0, 40));
        for (Order order : completedOrders) {
            Post p = order.getPost();
            if (p == null || order.getFinalPrice() == null || order.getFinalPrice().signum() <= 0) continue;
            if (query.excludePostId() != null && query.excludePostId().equals(p.getId())) continue;
            SpecProfile candSpec = extractSpecProfile(effectiveItemName, p.getTitle());
            double matchW = computeMatchWeight(query.itemId(), normBrand, queryTokens, querySpec,
                    p.getItemId(), p.getBrand(), p.getTitle(), candSpec);
            if (matchW <= 0) continue;
            long ageDays = Math.max(0, Duration.between(order.getCreatedAt(), now).toDays());
            double timeW = Math.exp(-lambda * ageDays);
            double totalW = timeW * matchW * 1.0; // Completed order = 1.0
            byPostId.put(p.getId(), new ComparableSample(
                    p.getTitle() != null ? p.getTitle() : "Đơn hàng hoàn tất",
                    order.getFinalPrice(),
                    order.getCreatedAt(),
                    true,
                    matchW,
                    totalW));
        }

        List<Post> listings = query.itemId() != null
                ? postRepository.findComparableListingsByItem(query.itemId(), since, PageRequest.of(0, 40))
                : postRepository.findComparableListingsByCategory(query.categoryId(), since, PageRequest.of(0, 40));
        for (Post p : listings) {
            if (query.excludePostId() != null && query.excludePostId().equals(p.getId())) continue;
            if (byPostId.containsKey(p.getId()) || p.getPrice() == null || p.getPrice().signum() <= 0) continue;
            SpecProfile candSpec = extractSpecProfile(effectiveItemName, p.getTitle());
            double matchW = computeMatchWeight(query.itemId(), normBrand, queryTokens, querySpec,
                    p.getItemId(), p.getBrand(), p.getTitle(), candSpec);
            if (matchW <= 0) continue;
            long ageDays = Math.max(0, Duration.between(p.getCreatedAt(), now).toDays());
            double timeW = Math.exp(-lambda * ageDays);
            double typeW = "SOLD".equalsIgnoreCase(p.getStatus()) ? 0.90 : 0.50;
            double totalW = timeW * matchW * typeW;
            byPostId.put(p.getId(), new ComparableSample(
                    p.getTitle() != null ? p.getTitle() : "Tin đăng nội sàn",
                    p.getPrice(),
                    p.getCreatedAt(),
                    "SOLD".equalsIgnoreCase(p.getStatus()),
                    matchW,
                    totalW));
        }
        return new ArrayList<>(byPostId.values());
    }

    static List<ComparableSample> filterOutliersByIqr(List<ComparableSample> samples) {
        if (samples.size() < 4) {
            return samples;
        }
        List<BigDecimal> sorted = samples.stream().map(ComparableSample::price).sorted().toList();
        BigDecimal q1 = percentile(sorted, 0.25);
        BigDecimal q3 = percentile(sorted, 0.75);
        BigDecimal iqr = q3.subtract(q1);
        if (iqr.signum() <= 0) {
            return samples;
        }
        BigDecimal fence = iqr.multiply(new BigDecimal("1.5"));
        BigDecimal low = q1.subtract(fence);
        BigDecimal high = q3.add(fence);
        List<ComparableSample> kept = samples.stream()
                .filter(s -> s.price().compareTo(low) >= 0 && s.price().compareTo(high) <= 0)
                .toList();
        return kept.isEmpty() ? samples : kept;
    }

    private List<ScoredReference> matchTier2References(
            ValuationQuery query,
            String normBrand,
            Set<String> queryTokens) {
        List<ValuationMarketReference> allActive = referenceRepository.findByActiveTrueOrderByUpdatedAtDesc();
        List<ScoredReference> scored = new ArrayList<>();

        for (ValuationMarketReference ref : allActive) {
            double score = 0.0;
            if (query.itemId() != null && query.itemId().equals(ref.getItemId())) {
                score += 0.45;
            } else if (query.categoryId() != null && query.categoryId().equals(ref.getCategoryId())) {
                score += 0.20;
            }

            String refBrand = normalize(ref.getBrand());
            if (!normBrand.isEmpty() && !refBrand.isEmpty()) {
                if (normBrand.equals(refBrand) || normBrand.contains(refBrand) || refBrand.contains(normBrand)) {
                    score += 0.30;
                }
            }

            Set<String> refTokens = tokenize(joinParts(ref.getBrand(), ref.getModelKeyword(), ref.getSearchKeywords()));
            double overlap = jaccardOverlap(queryTokens, refTokens);
            score += overlap * 0.45;

            if (score >= 0.35) {
                scored.add(new ScoredReference(ref, Math.min(1.0, score)));
            }
        }

        scored.sort(Comparator.comparingDouble(ScoredReference::score).reversed());
        return scored.stream().limit(5).toList();
    }

    private Tier3Outcome resolveTier3WithCacheAndQuota(ValuationQuery query, AiValuationPolicy policy) {
        String queryText = joinParts(query.itemName(), query.brand(), query.title());
        if (queryText.isBlank()) {
            return Tier3Outcome.empty();
        }
        String cacheKey = buildCacheKey(query.itemId(), query.brand(), query.title());
        Instant now = Instant.now();

        // Layer 2: Check DB Cache (TTL configurable, default 72h; auto-refresh legacy entries with blocked social links or unformatted Serper sources)
        Optional<ValuationWebGroundingCache> cachedOpt = webCacheRepository.findByCacheKey(cacheKey);
        if (cachedOpt.isPresent()) {
            ValuationWebGroundingCache cached = cachedOpt.get();
            List<ValuationEvidenceItemResponse> cachedSources = parseCachedSources(cached.getSourcesJson());
            boolean needsUpgradeRefresh = cachedSources.stream().anyMatch(s ->
                    GoogleSearchPriceGroundingClient.isBlockedSocialOrOpaqueUrl(s.sourceUrl())
                            || "Google Search (Serper)".equals(s.sourceName()));
            if (cached.getExpiresAt() != null && cached.getExpiresAt().isAfter(now) && !needsUpgradeRefresh) {
                cached.setHitCount(cached.getHitCount() + 1);
                webCacheRepository.save(cached);
                return new Tier3Outcome(cached.getEstimatedMin(), cached.getEstimatedMax(), cachedSources, true);
            }
        }

        // Layer 3: Daily Quota Guard + Circuit Breaker check
        long usedLast24h = webCacheRepository.countByFetchedAtAfter(now.minus(24, ChronoUnit.HOURS));
        if (usedLast24h >= policy.getGoogleSearchDailyLimit()) {
            log.warn("Google Search Grounding daily limit ({}/{}) reached; skipping live call",
                    usedLast24h, policy.getGoogleSearchDailyLimit());
            return Tier3Outcome.empty();
        }

        Optional<GoogleSearchPriceGroundingClient.WebGroundingResult> liveOpt =
                googleSearchClient.searchMarketPrice(queryText, policy.getGoogleSearchTimeoutMs());
        if (liveOpt.isEmpty() && ollamaWebSearchClient != null) {
            liveOpt = ollamaWebSearchClient.searchMarketPrice(queryText, policy.getGoogleSearchTimeoutMs());
        }
        if (liveOpt.isEmpty() && serperWebSearchClient != null) {
            liveOpt = serperWebSearchClient.searchMarketPrice(queryText, policy.getGoogleSearchTimeoutMs());
        }
        if (liveOpt.isEmpty()) {
            return Tier3Outcome.empty();
        }

        GoogleSearchPriceGroundingClient.WebGroundingResult live = liveOpt.get();
        ValuationWebGroundingCache entry = cachedOpt.orElseGet(ValuationWebGroundingCache::new);
        entry.setCacheKey(cacheKey);
        entry.setItemId(query.itemId());
        entry.setQueryText(queryText);
        entry.setEstimatedMin(live.estimatedMin());
        entry.setEstimatedMax(live.estimatedMax());
        entry.setSourcesJson(writeSourcesJson(live.sources()));
        entry.setFetchedAt(now);
        entry.setExpiresAt(now.plus(Math.max(1, policy.getGoogleSearchCacheTtlHours()), ChronoUnit.HOURS));
        webCacheRepository.save(entry);

        return new Tier3Outcome(live.estimatedMin(), live.estimatedMax(), live.sources(), false);
    }

    private CombinedAnchor combineAnchors(
            boolean tier1Sufficient,
            boolean tier1AnchorEligible,
            BigDecimal compP25,
            BigDecimal compWeighted,
            BigDecimal compP75,
            BigDecimal benchMin,
            BigDecimal benchMax,
            BigDecimal webMin,
            BigDecimal webMax) {
        BigDecimal benchMid = midpoint(benchMin, benchMax);
        BigDecimal webMid = midpoint(webMin, webMax);
        BigDecimal eligibleCompWeighted = tier1AnchorEligible ? compWeighted : null;

        List<BigDecimal> tierMids = new ArrayList<>();
        if (eligibleCompWeighted != null) tierMids.add(eligibleCompWeighted);
        if (benchMid != null) tierMids.add(benchMid);
        if (webMid != null) tierMids.add(webMid);

        double spreadRatio = 0.0;
        if (tierMids.size() >= 2) {
            BigDecimal lo = tierMids.stream().min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
            BigDecimal hi = tierMids.stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
            if (lo.signum() > 0) {
                spreadRatio = hi.subtract(lo).divide(lo, 4, RoundingMode.HALF_UP).doubleValue();
            }
        }

        BigDecimal anchorMid;
        BigDecimal anchorMin;
        BigDecimal anchorMax;

        if (eligibleCompWeighted != null && tier1Sufficient && benchMid != null) {
            // Formula: 70% Tier 1 + 30% Tier 2
            anchorMid = eligibleCompWeighted.multiply(new BigDecimal("0.70"))
                    .add(benchMid.multiply(new BigDecimal("0.30")))
                    .setScale(0, RoundingMode.HALF_UP);
            anchorMin = compP25 != null && benchMin != null
                    ? compP25.multiply(new BigDecimal("0.70")).add(benchMin.multiply(new BigDecimal("0.30"))).setScale(0, RoundingMode.HALF_UP)
                    : (compP25 != null ? compP25 : benchMin);
            anchorMax = compP75 != null && benchMax != null
                    ? compP75.multiply(new BigDecimal("0.70")).add(benchMax.multiply(new BigDecimal("0.30"))).setScale(0, RoundingMode.HALF_UP)
                    : (compP75 != null ? compP75 : benchMax);
        } else if (eligibleCompWeighted != null && tier1Sufficient) {
            anchorMid = eligibleCompWeighted;
            anchorMin = compP25 != null ? compP25 : eligibleCompWeighted;
            anchorMax = compP75 != null ? compP75 : eligibleCompWeighted;
        } else if (eligibleCompWeighted != null && benchMid != null) {
            anchorMid = eligibleCompWeighted.multiply(new BigDecimal("0.50"))
                    .add(benchMid.multiply(new BigDecimal("0.50")))
                    .setScale(0, RoundingMode.HALF_UP);
            anchorMin = minNonNull(compP25, benchMin);
            anchorMax = maxNonNull(compP75, benchMax);
        } else if (benchMid != null) {
            anchorMid = benchMid;
            anchorMin = benchMin;
            anchorMax = benchMax;
        } else if (eligibleCompWeighted != null && webMid != null) {
            anchorMid = eligibleCompWeighted.multiply(new BigDecimal("0.55"))
                    .add(webMid.multiply(new BigDecimal("0.45")))
                    .setScale(0, RoundingMode.HALF_UP);
            anchorMin = minNonNull(compP25, webMin);
            anchorMax = maxNonNull(compP75, webMax);
        } else if (webMid != null) {
            anchorMid = webMid;
            anchorMin = webMin != null ? webMin : webMid;
            anchorMax = webMax != null ? webMax : webMid;
        } else if (eligibleCompWeighted != null) {
            anchorMid = eligibleCompWeighted;
            anchorMin = compP25 != null ? compP25 : eligibleCompWeighted;
            anchorMax = compP75 != null ? compP75 : eligibleCompWeighted;
        } else {
            return new CombinedAnchor(null, null, null, 0.0);
        }
        return new CombinedAnchor(anchorMin, anchorMid, anchorMax, spreadRatio);
    }

    private double computeMatchWeight(
            UUID queryItemId,
            String normBrand,
            Set<String> queryTokens,
            SpecProfile querySpec,
            UUID candidateItemId,
            String candidateBrand,
            String candidateTitle,
            SpecProfile candidateSpec) {
        double specMultiplier = computeSpecCompatibility(querySpec, candidateSpec);
        if (specMultiplier <= 0.0) {
            return 0.0;
        }
        boolean sameItem = queryItemId != null && queryItemId.equals(candidateItemId);
        String candBrand = normalize(candidateBrand);
        boolean sameBrand = !normBrand.isEmpty() && !candBrand.isEmpty()
                && (normBrand.equals(candBrand) || normBrand.contains(candBrand) || candBrand.contains(normBrand));
        double tokenOverlap = jaccardOverlap(queryTokens, tokenize(joinParts(candidateBrand, candidateTitle)));

        double baseWeight;
        if (sameItem && sameBrand && tokenOverlap >= 0.25) baseWeight = 1.0;
        else if (sameItem && sameBrand) baseWeight = 0.75;
        else if (sameItem) baseWeight = 0.45 + Math.min(0.20, tokenOverlap * 0.4);
        else if (sameBrand && tokenOverlap >= 0.30) baseWeight = 0.45;
        else return 0.0;

        return baseWeight * specMultiplier;
    }

    static SpecProfile extractSpecProfile(String itemName, String title) {
        String context = normalize(joinParts(itemName, title));
        boolean laundry = containsAny(context, "may giat", "may say", "giat say", "washer", "dryer");
        boolean ac = containsAny(context, "may lanh", "dieu hoa", "air conditioner");
        boolean screen = containsAny(context, "tivi", " tv", "tv ", "man hinh", "monitor");
        boolean volume = containsAny(context, "tu lanh", "tu dong", "tu mat", "noi com", "noi chien",
                "noi ap suat", "lo nuong", "lo vi song", "binh nong lanh", "may nuoc nong",
                "may loc nuoc", "am sieu toc", "may rua chen", "may rua bat", "binh thuy");
        if (!laundry && !ac && !screen && !volume) {
            return SpecProfile.EMPTY;
        }

        // Title-only explicit contradiction filter: never scans description or Lalamove shipping_weight
        String normTitle = normalizePreservingDecimals(title);
        Double kg = laundry ? extractUnitValue(normTitle, KG_PATTERN, 3.0, 25.0) : null;
        Double hp = ac ? extractHpOrBtu(normTitle) : null;
        Double liters = volume ? extractUnitValue(normTitle, LITER_PATTERN, 0.5, 1500.0) : null;
        Double inches = screen ? extractUnitValue(normTitle, INCH_PATTERN, 15.0, 120.0) : null;

        return new SpecProfile(kg, hp, liters, inches);
    }

    static double computeSpecCompatibility(SpecProfile query, SpecProfile candidate) {
        if (query == null || candidate == null) {
            return 1.0;
        }
        double multiplier = 1.0;
        multiplier = applyUnitCompatibility(multiplier, query.capacityKg(), candidate.capacityKg());
        if (multiplier <= 0.0) return 0.0;
        multiplier = applyUnitCompatibility(multiplier, query.coolingHp(), candidate.coolingHp());
        if (multiplier <= 0.0) return 0.0;
        multiplier = applyUnitCompatibility(multiplier, query.volumeLiters(), candidate.volumeLiters());
        if (multiplier <= 0.0) return 0.0;
        multiplier = applyUnitCompatibility(multiplier, query.screenInches(), candidate.screenInches());
        return multiplier;
    }

    private static double applyUnitCompatibility(double currentMultiplier, Double qVal, Double cVal) {
        if (qVal == null || cVal == null || qVal <= 0 || cVal <= 0) {
            return currentMultiplier;
        }
        double diffRatio = Math.abs(qVal - cVal) / Math.min(qVal, cVal);
        if (diffRatio > 0.30) {
            return 0.0;
        }
        if (diffRatio > 0.15) {
            return Math.min(currentMultiplier, 0.55);
        }
        return currentMultiplier;
    }

    private static Double extractHpOrBtu(String normText) {
        Double hp = extractUnitValue(normText, HP_PATTERN, 0.5, 10.0);
        if (hp != null) {
            return hp;
        }
        if (normText == null || normText.isEmpty()) {
            return null;
        }
        Matcher m = BTU_PATTERN.matcher(normText);
        if (m.find()) {
            String digits = m.group(1).replaceAll("[^0-9]", "");
            if (!digits.isEmpty()) {
                try {
                    double btu = Double.parseDouble(digits);
                    if (btu >= 5000.0 && btu <= 100000.0) {
                        return Math.round((btu / 9000.0) * 100.0) / 100.0;
                    }
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private static Double extractUnitValue(String normText, Pattern pattern, double minValid, double maxValid) {
        if (normText == null || normText.isEmpty()) {
            return null;
        }
        Matcher m = pattern.matcher(normText);
        while (m.find()) {
            String numStr = m.group(1).replace(',', '.');
            try {
                double val = Double.parseDouble(numStr);
                if (val >= minValid && val <= maxValid) {
                    return val;
                }
            } catch (NumberFormatException ignored) {
                // continue searching
            }
        }
        return null;
    }

    private static boolean containsAny(String text, String... keywords) {
        String padded = " " + text + " ";
        for (String kw : keywords) {
            if (padded.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizePreservingDecimals(String text) {
        if (text == null || text.isBlank()) return "";
        String decomposed = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replaceAll("[^a-z0-9.,\"\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String buildEvidenceSummary(
            int compCount,
            int benchCount,
            int webCount,
            BigDecimal compP25,
            BigDecimal compP75,
            BigDecimal benchMin,
            BigDecimal benchMax,
            BigDecimal webMin,
            BigDecimal webMax,
            boolean webCacheHit) {
        List<String> parts = new ArrayList<>();
        if (compCount > 0) {
            String range = compP25 != null && compP75 != null
                    ? " (P25-P75: " + formatVndPlain(compP25) + " - " + formatVndPlain(compP75) + " VND)"
                    : "";
            parts.add(compCount + " giao dịch/tin đăng nội sàn" + range);
        }
        if (benchCount > 0) {
            String range = benchMin != null && benchMax != null
                    ? " (" + formatVndPlain(benchMin) + " - " + formatVndPlain(benchMax) + " VND)"
                    : "";
            parts.add(benchCount + " chuẩn giá hệ thống RAG" + range);
        }
        if (webCount > 0) {
            String range = webMin != null && webMax != null
                    ? " (" + formatVndPlain(webMin) + " - " + formatVndPlain(webMax) + " VND)"
                    : "";
            parts.add(webCount + " nguồn thị trường web" + (webCacheHit ? " [Cache]" : "") + range);
        }
        if (parts.isEmpty()) {
            return "Chưa tìm thấy giao dịch nội sàn, chuẩn giá RAG hoặc nguồn thị trường trực tuyến phù hợp.";
        }
        return "Căn cứ dữ liệu: " + String.join(" | ", parts) + ".";
    }

    private String buildPromptGroundingBlock(
            ValuationPricingRegime regime,
            BigDecimal annualDepRate,
            SpecProfile querySpec,
            int compCount,
            int completedCompCount,
            boolean tier1AnchorEligible,
            int minComparableSamples,
            BigDecimal compP25,
            BigDecimal compWeighted,
            BigDecimal compP75,
            int benchCount,
            BigDecimal benchMin,
            BigDecimal benchMax,
            BigDecimal newRetailPrice,
            int webCount,
            BigDecimal webMin,
            BigDecimal webMax,
            List<ValuationEvidenceItemResponse> evidences) {
        StringBuilder sb = new StringBuilder();
        sb.append("CHẾ ĐỘ ĐỊNH GIÁ ÁP DỤNG: ").append(regime.name());
        if (regime == ValuationPricingRegime.STANDARD_DEPRECIATION) {
            sb.append(" (Khấu hao chuẩn đồ gia dụng, tỷ lệ tham chiếu ")
                    .append(annualDepRate.multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP))
                    .append("%/năm; không định giá đồ cũ vượt 95% giá mua mới)");
        } else if (regime == ValuationPricingRegime.MARKET_INDEXED) {
            sb.append(" (Biến động theo thị trường: KHÔNG ép giảm giá theo năm mua, ưu tiên giá thị trường gần nhất)");
        } else {
            sb.append(" (Hàng hiếm/vintage/có thể tăng giá: TẮT khấu hao theo năm, KHÔNG khóa trần theo giá mua gốc, định giá hoàn toàn theo bằng chứng thị trường)");
        }
        sb.append("\n");
        if (querySpec != null && !querySpec.isEmpty()) {
            sb.append("- Thông số quy mô sản phẩm đang định giá: ").append(querySpec.summary()).append("\n");
        }
        if (compCount > 0) {
            int activeOnlyCount = Math.max(0, compCount - completedCompCount);
            sb.append("- Tầng 1 (Nội sàn - ").append(compCount).append(" mẫu sau lọc IQR: ")
                    .append(completedCompCount).append(" đơn hoàn tất/đã bán, ")
                    .append(activeOnlyCount).append(" tin đang rao): ")
                    .append("P25=").append(compP25).append(", WeightedAnchor=").append(compWeighted)
                    .append(", P75=").append(compP75).append(" VND");
            if (!tier1AnchorEligible) {
                sb.append(" [Tham khảo phụ - chưa đủ chuẩn thống kê (>= ").append(minComparableSamples)
                        .append(" mẫu khớp mạnh hoặc đơn chốt thật cùng hãng), KHÔNG dùng làm neo giá chính; hãy ưu tiên bám sát Tầng 2 / Tầng 3]");
            }
            sb.append("\n");
        }
        if (benchCount > 0) {
            sb.append("- Tầng 2 (Kho chuẩn giá RAG Admin - ").append(benchCount).append(" mốc): ")
                    .append("UsedRange=").append(benchMin).append("..").append(benchMax).append(" VND");
            if (newRetailPrice != null) {
                sb.append(", NewRetailPrice=").append(newRetailPrice).append(" VND");
            }
            sb.append("\n");
        }
        if (webCount > 0) {
            sb.append("- Tầng 3 (Google Search Grounding - ").append(webCount).append(" nguồn): ")
                    .append("MarketRange=").append(webMin).append("..").append(webMax).append(" VND\n");
        }
        if (!evidences.isEmpty()) {
            sb.append("- Chi tiết nguồn tham chiếu:\n");
            for (ValuationEvidenceItemResponse e : evidences.stream().limit(6).toList()) {
                sb.append("  * [").append(e.sourceTier()).append("] ").append(e.title())
                        .append(" | ").append(e.sourceName());
                if (e.referencePrice() != null) {
                    sb.append(" | ~").append(e.referencePrice()).append(" VND");
                }
                sb.append("\n");
            }
        }
        return sb.toString();
    }

    static BigDecimal percentile(List<BigDecimal> sorted, double p) {
        if (sorted.isEmpty()) return null;
        if (sorted.size() == 1) return sorted.get(0);
        double index = p * (sorted.size() - 1);
        int lo = (int) Math.floor(index);
        int hi = (int) Math.ceil(index);
        if (lo == hi) return sorted.get(lo);
        BigDecimal frac = BigDecimal.valueOf(index - lo);
        return sorted.get(lo)
                .add(sorted.get(hi).subtract(sorted.get(lo)).multiply(frac))
                .setScale(0, RoundingMode.HALF_UP);
    }

    static BigDecimal weightedAverage(List<ComparableSample> samples) {
        double sumWeighted = 0.0;
        double sumWeights = 0.0;
        for (ComparableSample s : samples) {
            sumWeighted += s.price().doubleValue() * s.totalWeight();
            sumWeights += s.totalWeight();
        }
        if (sumWeights <= 0) {
            return samples.get(0).price();
        }
        return BigDecimal.valueOf(sumWeighted / sumWeights).setScale(0, RoundingMode.HALF_UP);
    }

    private BigDecimal midpoint(BigDecimal a, BigDecimal b) {
        if (a == null && b == null) return null;
        if (a == null) return b;
        if (b == null) return a;
        return a.add(b).divide(BigDecimal.valueOf(2), 0, RoundingMode.HALF_UP);
    }

    private BigDecimal minNonNull(BigDecimal a, BigDecimal b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.min(b);
    }

    private BigDecimal maxNonNull(BigDecimal a, BigDecimal b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.max(b);
    }

    private String buildCacheKey(UUID itemId, String brand, String title) {
        String key = "v10|" + (itemId != null ? itemId.toString() : "none")
                + "|" + normalize(brand)
                + "|" + normalize(title);
        return key.length() > 250 ? key.substring(0, 250) : key;
    }

    private List<ValuationEvidenceItemResponse> parseCachedSources(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<ValuationEvidenceItemResponse> list = objectMapper.readValue(json, EVIDENCE_LIST_TYPE);
            return list == null ? List.of() : list;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private String writeSourcesJson(List<ValuationEvidenceItemResponse> sources) {
        try {
            return objectMapper.writeValueAsString(sources == null ? List.of() : sources);
        } catch (Exception ignored) {
            return "[]";
        }
    }

    static String normalize(String text) {
        if (text == null || text.isBlank()) return "";
        String decomposed = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    static Set<String> tokenize(String text) {
        String norm = normalize(text);
        if (norm.isEmpty()) return Set.of();
        Set<String> tokens = new HashSet<>();
        for (String tok : norm.split(" ")) {
            if (tok.length() >= 2) tokens.add(tok);
        }
        return tokens;
    }

    static double jaccardOverlap(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        long intersection = a.stream().filter(b::contains).count();
        if (intersection == 0) return 0.0;
        int union = a.size() + b.size() - (int) intersection;
        return union <= 0 ? 0.0 : (double) intersection / union;
    }

    private static String joinParts(String... parts) {
        List<String> nonEmpty = new ArrayList<>();
        for (String p : parts) {
            if (p != null && !p.isBlank()) nonEmpty.add(p.trim());
        }
        return String.join(" ", nonEmpty);
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private String formatVndPlain(BigDecimal value) {
        return value == null ? "0" : String.format(Locale.US, "%,.0f", value).replace(',', '.');
    }

    record ComparableSample(
            String title,
            BigDecimal price,
            Instant recordedAt,
            boolean completedOrder,
            double matchWeight,
            double totalWeight
    ) {
    }

    private record ScoredReference(ValuationMarketReference ref, double score) {
    }

    private record Tier3Outcome(
            BigDecimal min,
            BigDecimal max,
            List<ValuationEvidenceItemResponse> sources,
            boolean cacheHit
    ) {
        static Tier3Outcome empty() {
            return new Tier3Outcome(null, null, List.of(), false);
        }
    }

    private record CombinedAnchor(
            BigDecimal min,
            BigDecimal median,
            BigDecimal max,
            double crossTierSpreadRatio
    ) {
    }

    record SpecProfile(
            Double capacityKg,
            Double coolingHp,
            Double volumeLiters,
            Double screenInches
    ) {
        static final SpecProfile EMPTY = new SpecProfile(null, null, null, null);

        boolean isEmpty() {
            return capacityKg == null && coolingHp == null && volumeLiters == null && screenInches == null;
        }

        String summary() {
            List<String> parts = new ArrayList<>();
            if (capacityKg != null) parts.add(capacityKg + "kg");
            if (coolingHp != null) parts.add(coolingHp + "HP");
            if (volumeLiters != null) parts.add(volumeLiters + "L");
            if (screenInches != null) parts.add(screenInches + " inch");
            return String.join(", ", parts);
        }
    }
}

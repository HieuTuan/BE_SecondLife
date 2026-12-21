package com.secondlife.secondlife.service.impl;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.secondlife.secondlife.dto.response.AiPriceEstimationResponse;
import com.secondlife.secondlife.entity.AiPriceEstimate;
import com.secondlife.secondlife.entity.AiValuationPolicy;
import com.secondlife.secondlife.entity.Category;
import com.secondlife.secondlife.entity.Item;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.enums.CreditType;
import com.secondlife.secondlife.enums.ValuationConfidenceLevel;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.integration.ai.AiPriceProvider;
import com.secondlife.secondlife.mapper.AiPriceEstimationMapper;
import com.secondlife.secondlife.repository.AiPriceEstimateRepository;
import com.secondlife.secondlife.repository.CategoryRepository;
import com.secondlife.secondlife.repository.ItemRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.service.AiValuationPolicyService;
import com.secondlife.secondlife.service.AiValuationService;
import com.secondlife.secondlife.service.ListingAccessService;
import com.secondlife.secondlife.service.ListingCreditService;
import com.secondlife.secondlife.service.ListingFingerprint;
import com.secondlife.secondlife.service.ValuationEvidenceRetrievalService;
import com.secondlife.secondlife.service.ValuationGuardrailService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service("aiValuationService")
@RequiredArgsConstructor
public class AiValuationServiceImpl implements AiValuationService {

    private final ListingAccessService access;
    private final ListingCreditService credits;
    private final AiPriceEstimateRepository estimates;
    private final PostRepository posts;
    private final AiPriceProvider provider;
    private final ObjectMapper mapper;
    private final CategoryRepository categories;
    private final ItemRepository items;
    private final ListingFingerprint listingFingerprint;
    private final AiPriceEstimationMapper aiPriceEstimationMapper;

    private AiValuationPolicyService policyService;
    private ValuationEvidenceRetrievalService evidenceRetrievalService;
    private ValuationGuardrailService guardrailService;

    @Autowired(required = false)
    public void setPolicyService(AiValuationPolicyService policyService) {
        this.policyService = policyService;
    }

    @Autowired(required = false)
    public void setEvidenceRetrievalService(ValuationEvidenceRetrievalService evidenceRetrievalService) {
        this.evidenceRetrievalService = evidenceRetrievalService;
    }

    @Autowired(required = false)
    public void setGuardrailService(ValuationGuardrailService guardrailService) {
        this.guardrailService = guardrailService;
    }

    @Transactional
    public AiPriceEstimationResponse create(UUID userId, UUID postId, UUID requestId) {
        if (requestId == null) throw new BadRequestException("requestId is required");
        Post post = access.owned(userId, postId, true);
        String categoryName = post.getCategoryId() == null ? null
                : categories.findById(post.getCategoryId()).map(Category::getName).orElse(null);
        String itemName = post.getItemId() == null ? null
                : items.findById(post.getItemId()).map(Item::getName).orElse(null);

        String baseSnapshot = snapshot(post, categoryName, itemName, null);
        String fingerprint = listingFingerprint.sha256(baseSnapshot);
        var existing = estimates.findByListingIdAndRequestId(postId, requestId);
        if (existing.isPresent()) {
            if (!fingerprint.equals(existing.get().getInputFingerprint()))
                throw new ConflictException("requestId was already used with different product details; use a new requestId");
            return aiPriceEstimationMapper.toEstimateResponse(existing.get());
        }
        access.requireDraft(post);
        if (!post.isDescriptionAccepted())
            throw new ConflictException("Accept the product description before valuation");
        if (post.getTitle() == null || post.getTitle().isBlank() || post.getDescription() == null || post.getDescription().isBlank())
            throw new BadRequestException("Save a product title and description before requesting valuation");

        AiValuationPolicy policy = policyService != null ? policyService.getActivePolicyEntity() : null;
        ValuationEvidenceRetrievalService.ValuationEvidenceBundle bundle = null;
        if (evidenceRetrievalService != null && policy != null) {
            bundle = evidenceRetrievalService.retrieve(
                    new ValuationEvidenceRetrievalService.ValuationQuery(
                            postId,
                            post.getCategoryId(),
                            post.getItemId(),
                            categoryName,
                            itemName,
                            post.getBrand(),
                            post.getTitle(),
                            post.getDescription(),
                            post.getItemCondition()),
                    policy);
        }

        // Honest Abstain: if evidence is missing or too weak across all 3 tiers & policy abstain enabled -> DO NOT consume credit!
        if (bundle != null && guardrailService != null && policy != null
                && guardrailService.shouldAbstain(bundle, policy)) {
            AiPriceEstimate abstainedEst = new AiPriceEstimate();
            abstainedEst.setListingId(postId);
            abstainedEst.setRequestId(requestId);
            abstainedEst.setInputFingerprint(fingerprint);
            abstainedEst.setInputSnapshot(baseSnapshot);
            abstainedEst.setModelVersion("hybrid-rag-abstain");
            abstainedEst.setConfidenceLevel(ValuationConfidenceLevel.INSUFFICIENT_DATA.name());
            abstainedEst.setConfidenceScore(0);
            abstainedEst.setPricingRegime(bundle.pricingRegime().name());
            abstainedEst.setAbstained(true);
            abstainedEst.setGuardrailApplied(true);
            abstainedEst.setGuardrailNote(bundle.totalEvidenceCount() == 0
                    ? "Chưa đủ dữ liệu thị trường đáng tin cậy ở cả 3 tầng nguồn. Hệ thống không trừ lượt định giá AI của bạn; vui lòng tự nhập mức giá mong muốn."
                    : "Chỉ tìm thấy ít tin tham khảo chưa đủ độ khớp/tin cậy để định giá chính xác. Hệ thống không trừ lượt định giá AI của bạn; vui lòng tự nhập mức giá mong muốn.");
            abstainedEst.setEvidenceSummary(bundle.evidenceSummary());
            abstainedEst.setEvidenceJson(writeEvidenceJson(bundle.evidences()));
            abstainedEst.setComparableCount(bundle.comparableCount());
            abstainedEst.setBenchmarkCount(bundle.benchmarkCount());
            abstainedEst.setWebSourceCount(bundle.webSourceCount());
            abstainedEst.setCreatedAt(Instant.now());
            abstainedEst = estimates.save(abstainedEst);
            return aiPriceEstimationMapper.toEstimateResponse(abstainedEst);
        }

        credits.consume(userId, CreditType.VALUATION, "VALUATION:" + postId + ":" + requestId);

        String groundedSnapshot = bundle == null
                ? baseSnapshot
                : snapshot(post, categoryName, itemName, bundle.promptGroundingBlock());
        var imageUrls = post.getImageUrls();
        var rawResult = imageUrls.isEmpty() ? provider.estimate(groundedSnapshot) : provider.estimate(groundedSnapshot, imageUrls);

        ValuationGuardrailService.GuardrailDecision decision = (bundle != null && guardrailService != null && policy != null)
                ? guardrailService.evaluate(rawResult, bundle, policy)
                : null;

        AiPriceEstimate estimate = new AiPriceEstimate();
        estimate.setListingId(postId);
        estimate.setRequestId(requestId);
        estimate.setInputFingerprint(fingerprint);
        estimate.setInputSnapshot(groundedSnapshot);
        estimate.setModelVersion(rawResult.modelVersion());
        estimate.setFairPriceMin(decision != null ? decision.finalMin() : rawResult.min());
        estimate.setFairPriceMax(decision != null ? decision.finalMax() : rawResult.max());
        estimate.setSuggestedPrice(decision != null ? decision.finalSuggested() : rawResult.suggested());
        estimate.setExpectedSellTime(rawResult.expectedSellTime());
        if (decision != null && bundle != null) {
            estimate.setConfidenceLevel(decision.confidenceLevel().name());
            estimate.setConfidenceScore(decision.confidenceScore());
            estimate.setPricingRegime(bundle.pricingRegime().name());
            estimate.setAbstained(false);
            estimate.setGuardrailApplied(decision.guardrailApplied());
            estimate.setGuardrailNote(decision.guardrailNote());
            estimate.setEvidenceSummary(bundle.evidenceSummary());
            estimate.setEvidenceJson(writeEvidenceJson(bundle.evidences()));
            estimate.setComparableCount(bundle.comparableCount());
            estimate.setBenchmarkCount(bundle.benchmarkCount());
            estimate.setWebSourceCount(bundle.webSourceCount());
        }
        estimate.setCreatedAt(Instant.now());
        estimate = estimates.save(estimate);
        post.setAiSuggestedPrice(estimate.getSuggestedPrice());
        posts.save(post);
        return aiPriceEstimationMapper.toEstimateResponse(estimate);
    }

    @Transactional(readOnly = true)
    public AiPriceEstimationResponse latest(UUID userId, UUID postId) {
        access.owned(userId, postId, false);
        return estimates.findFirstByListingIdOrderByCreatedAtDescIdDesc(postId)
                .map(aiPriceEstimationMapper::toEstimateResponse)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public Page<AiPriceEstimationResponse> history(UUID userId, UUID postId, Pageable pageable) {
        access.owned(userId, postId, false);
        return estimates.findByListingIdOrderByCreatedAtDescIdDesc(postId, pageable).map(aiPriceEstimationMapper::toEstimateResponse);
    }

    private String writeEvidenceJson(Object evidences) {
        try {
            return mapper.writeValueAsString(evidences == null ? List.of() : evidences);
        } catch (Exception ignored) {
            return "[]";
        }
    }

    private String snapshot(Post p, String category, String item, String groundingEvidence) {
        return mapper.writeValueAsString(new ProductInput(p.getCategoryId(), p.getItemId(), category, item,
                p.getBrand(), p.getTitle(), p.getDescription(), p.getItemCondition(), p.getImageUrl(),
                p.getImages().isEmpty() ? List.of() : p.getImageUrls(), groundingEvidence));
    }

    private record ProductInput(UUID categoryId, UUID itemId, String category, String item,
                                @JsonInclude(JsonInclude.Include.NON_NULL)
                                String brand,
                                String title, String description, String itemCondition, String imageUrl,
                                @JsonInclude(JsonInclude.Include.NON_EMPTY)
                                List<String> imageUrls,
                                @JsonInclude(JsonInclude.Include.NON_NULL)
                                String groundingEvidence) {}
}

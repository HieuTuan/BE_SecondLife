package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.BulkImportValuationReferencesRequest;
import com.secondlife.secondlife.dto.request.UpsertValuationMarketReferenceRequest;
import com.secondlife.secondlife.dto.response.AdminValuationAuditLogResponse;
import com.secondlife.secondlife.dto.response.ValuationEvidenceItemResponse;
import com.secondlife.secondlife.dto.response.ValuationMarketReferenceResponse;
import com.secondlife.secondlife.entity.AiPriceEstimate;
import com.secondlife.secondlife.entity.Category;
import com.secondlife.secondlife.entity.Item;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.entity.ValuationMarketReference;
import com.secondlife.secondlife.enums.ValuationPricingRegime;
import com.secondlife.secondlife.exception.BadRequestException;
import com.secondlife.secondlife.exception.NotFoundException;
import com.secondlife.secondlife.mapper.AiPriceEstimationMapper;
import com.secondlife.secondlife.repository.AiPriceEstimateRepository;
import com.secondlife.secondlife.repository.CategoryRepository;
import com.secondlife.secondlife.repository.ItemRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.ValuationMarketReferenceRepository;
import com.secondlife.secondlife.service.ValuationMarketReferenceService;
import lombok.RequiredArgsConstructor;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ValuationMarketReferenceServiceImpl implements ValuationMarketReferenceService {

    private final ValuationMarketReferenceRepository referenceRepository;
    private final CategoryRepository categoryRepository;
    private final ItemRepository itemRepository;
    private final AiPriceEstimateRepository estimateRepository;
    private final PostRepository postRepository;
    private final AiPriceEstimationMapper aiPriceEstimationMapper;

    @Override
    @Transactional(readOnly = true)
    public Page<ValuationMarketReferenceResponse> searchAdmin(
            UUID categoryId,
            UUID itemId,
            ValuationPricingRegime regime,
            boolean activeOnly,
            String q,
            Pageable pageable) {
        String query = q == null ? "" : q.trim().toLowerCase();
        Specification<ValuationMarketReference> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("categoryId"), categoryId));
            }
            if (itemId != null) {
                predicates.add(cb.equal(root.get("itemId"), itemId));
            }
            if (regime != null) {
                predicates.add(cb.equal(root.get("pricingRegime"), regime));
            }
            if (activeOnly) {
                predicates.add(cb.isTrue(root.get("active")));
            }
            if (!query.isEmpty()) {
                String pattern = "%" + query + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("brand"), "")), pattern),
                        cb.like(cb.lower(root.get("modelKeyword")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("searchKeywords"), "")), pattern),
                        cb.like(cb.lower(root.get("sourceName")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Pageable sortedPageable = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "updatedAt"));
        Page<ValuationMarketReference> page = referenceRepository.findAll(spec, sortedPageable);

        Map<UUID, Category> catMap = loadCategories(page.getContent().stream()
                .map(ValuationMarketReference::getCategoryId).filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<UUID, Item> itemMap = loadItems(page.getContent().stream()
                .map(ValuationMarketReference::getItemId).filter(Objects::nonNull).collect(Collectors.toSet()));

        return page.map(ref -> toResponse(
                ref,
                ref.getCategoryId() == null ? null : catMap.get(ref.getCategoryId()),
                ref.getItemId() == null ? null : itemMap.get(ref.getItemId())));
    }

    @Override
    @Transactional
    public ValuationMarketReferenceResponse create(UUID adminId, UpsertValuationMarketReferenceRequest request) {
        validateRequest(request);
        ValuationMarketReference ref = new ValuationMarketReference();
        ref.setId(UUID.randomUUID());
        ref.setCreatedBy(adminId);
        applyFields(ref, adminId, request);
        ValuationMarketReference saved = referenceRepository.save(ref);
        return toResponse(saved,
                saved.getCategoryId() == null ? null : categoryRepository.findById(saved.getCategoryId()).orElse(null),
                saved.getItemId() == null ? null : itemRepository.findById(saved.getItemId()).orElse(null));
    }

    @Override
    @Transactional
    public ValuationMarketReferenceResponse update(UUID adminId, UUID id, UpsertValuationMarketReferenceRequest request) {
        validateRequest(request);
        ValuationMarketReference ref = referenceRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chuẩn giá tham chiếu"));
        applyFields(ref, adminId, request);
        ValuationMarketReference saved = referenceRepository.save(ref);
        return toResponse(saved,
                saved.getCategoryId() == null ? null : categoryRepository.findById(saved.getCategoryId()).orElse(null),
                saved.getItemId() == null ? null : itemRepository.findById(saved.getItemId()).orElse(null));
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        ValuationMarketReference ref = referenceRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy chuẩn giá tham chiếu"));
        referenceRepository.delete(ref);
    }

    @Override
    @Transactional
    public List<ValuationMarketReferenceResponse> bulkImport(UUID adminId, BulkImportValuationReferencesRequest request) {
        List<ValuationMarketReferenceResponse> created = new ArrayList<>();
        for (UpsertValuationMarketReferenceRequest row : request.references()) {
            created.add(create(adminId, row));
        }
        return created;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AdminValuationAuditLogResponse> listAuditLogs(Pageable pageable) {
        Page<AiPriceEstimate> page = estimateRepository.findAllByOrderByCreatedAtDescIdDesc(pageable);
        Set<UUID> listingIds = page.getContent().stream()
                .map(AiPriceEstimate::getListingId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, Post> postMap = listingIds.isEmpty()
                ? Collections.emptyMap()
                : postRepository.findAllById(listingIds).stream()
                        .collect(Collectors.toMap(Post::getId, Function.identity()));
        Set<UUID> itemIds = postMap.values().stream()
                .map(Post::getItemId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, Item> itemMap = loadItems(itemIds);

        return page.map(est -> {
            Post post = est.getListingId() == null ? null : postMap.get(est.getListingId());
            Item item = post != null && post.getItemId() != null ? itemMap.get(post.getItemId()) : null;
            List<ValuationEvidenceItemResponse> evidences = aiPriceEstimationMapper.parseEvidences(est.getEvidenceJson());
            return AdminValuationAuditLogResponse.builder()
                    .estimateId(est.getId())
                    .listingId(est.getListingId())
                    .listingTitle(post != null ? post.getTitle() : null)
                    .itemName(item != null ? item.getName() : null)
                    .brand(post != null ? post.getBrand() : null)
                    .fairPriceMin(est.getFairPriceMin())
                    .fairPriceMax(est.getFairPriceMax())
                    .suggestedPrice(est.getSuggestedPrice())
                    .modelVersion(est.getModelVersion())
                    .confidenceLevel(est.getConfidenceLevel())
                    .confidenceScore(est.getConfidenceScore())
                    .pricingRegime(est.getPricingRegime())
                    .abstained(est.isAbstained())
                    .guardrailApplied(est.isGuardrailApplied())
                    .guardrailNote(est.getGuardrailNote())
                    .evidenceSummary(est.getEvidenceSummary())
                    .comparableCount(est.getComparableCount())
                    .benchmarkCount(est.getBenchmarkCount())
                    .webSourceCount(est.getWebSourceCount())
                    .evidences(evidences)
                    .createdAt(est.getCreatedAt())
                    .build();
        });
    }

    @Override
    @Transactional
    public ValuationMarketReferenceResponse promoteAuditLogToReference(UUID adminId, UUID estimateId) {
        AiPriceEstimate est = estimateRepository.findById(estimateId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy bản ghi kiểm toán định giá"));
        if (est.isAbstained() || est.getFairPriceMin() == null || est.getFairPriceMax() == null) {
            throw new BadRequestException("Không thể lưu làm chuẩn giá vì bản ghi này không có khoảng giá hợp lệ");
        }
        Post post = est.getListingId() == null ? null : postRepository.findById(est.getListingId()).orElse(null);
        List<ValuationEvidenceItemResponse> evidences = aiPriceEstimationMapper.parseEvidences(est.getEvidenceJson());
        String sourceUrl = evidences.stream()
                .map(ValuationEvidenceItemResponse::sourceUrl)
                .filter(u -> u != null && !u.isBlank())
                .findFirst()
                .orElse(null);
        String sourceName = evidences.stream()
                .map(ValuationEvidenceItemResponse::sourceName)
                .filter(n -> n != null && !n.isBlank())
                .findFirst()
                .orElse("Thẩm định AI kiểm toán từ hệ thống SecondLife");

        ValuationPricingRegime regime = ValuationPricingRegime.STANDARD_DEPRECIATION;
        if (est.getPricingRegime() != null) {
            try {
                regime = ValuationPricingRegime.valueOf(est.getPricingRegime());
            } catch (IllegalArgumentException ignored) {
                regime = ValuationPricingRegime.STANDARD_DEPRECIATION;
            }
        }

        String modelKeyword = post != null && post.getTitle() != null && !post.getTitle().isBlank()
                ? post.getTitle().trim()
                : "Chuẩn giá từ kiểm toán #" + estimateId.toString().substring(0, 8);
        if (modelKeyword.length() > 190) {
            modelKeyword = modelKeyword.substring(0, 190);
        }

        UpsertValuationMarketReferenceRequest req = new UpsertValuationMarketReferenceRequest(
                post != null ? post.getCategoryId() : null,
                post != null ? post.getItemId() : null,
                post != null ? post.getBrand() : null,
                modelKeyword,
                buildKeywords(post),
                null,
                est.getFairPriceMin(),
                est.getFairPriceMax(),
                regime,
                sourceName.length() > 155 ? sourceName.substring(0, 155) : sourceName,
                sourceUrl,
                LocalDate.now(),
                "Lưu tự động từ Nhật ký kiểm toán định giá AI (" + estimateId + ").",
                true
        );
        return create(adminId, req);
    }

    private void validateRequest(UpsertValuationMarketReferenceRequest request) {
        BigDecimal min = request.usedPriceMin();
        BigDecimal max = request.usedPriceMax();
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new BadRequestException("Giá cũ tối thiểu không được lớn hơn giá cũ tối đa");
        }
    }

    private void applyFields(ValuationMarketReference ref, UUID adminId, UpsertValuationMarketReferenceRequest req) {
        UUID resolvedCategoryId = req.categoryId();
        if (req.itemId() != null) {
            Item item = itemRepository.findById(req.itemId())
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy loại sản phẩm (Item)"));
            ref.setItemId(item.getId());
            if (resolvedCategoryId == null && item.getCategory() != null) {
                resolvedCategoryId = item.getCategory().getId();
            }
        } else {
            ref.setItemId(null);
        }
        if (resolvedCategoryId != null) {
            categoryRepository.findById(resolvedCategoryId)
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy danh mục sản phẩm"));
        }
        ref.setCategoryId(resolvedCategoryId);
        ref.setBrand(trimToNull(req.brand()));
        ref.setModelKeyword(req.modelKeyword().trim());
        ref.setSearchKeywords(trimToNull(req.searchKeywords()));
        ref.setNewRetailPrice(req.newRetailPrice());
        ref.setUsedPriceMin(req.usedPriceMin());
        ref.setUsedPriceMax(req.usedPriceMax());
        ref.setPricingRegime(req.pricingRegime() != null ? req.pricingRegime() : ValuationPricingRegime.STANDARD_DEPRECIATION);
        ref.setSourceName(req.sourceName().trim());
        ref.setSourceUrl(trimToNull(req.sourceUrl()));
        ref.setReferenceDate(req.referenceDate() != null ? req.referenceDate() : LocalDate.now());
        ref.setNotes(trimToNull(req.notes()));
        ref.setActive(req.active() == null || req.active());
        ref.setUpdatedBy(adminId);
    }

    private String buildKeywords(Post post) {
        if (post == null) return null;
        StringBuilder sb = new StringBuilder();
        if (post.getBrand() != null && !post.getBrand().isBlank()) {
            sb.append(post.getBrand().trim()).append(' ');
        }
        if (post.getTitle() != null && !post.getTitle().isBlank()) {
            sb.append(post.getTitle().trim());
        }
        String text = sb.toString().trim();
        return text.isEmpty() ? null : (text.length() > 950 ? text.substring(0, 950) : text);
    }

    private String trimToNull(String val) {
        if (val == null) return null;
        String t = val.trim();
        return t.isEmpty() ? null : t;
    }

    private Map<UUID, Category> loadCategories(Set<UUID> ids) {
        if (ids.isEmpty()) return Collections.emptyMap();
        return categoryRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Category::getId, Function.identity()));
    }

    private Map<UUID, Item> loadItems(Set<UUID> ids) {
        if (ids.isEmpty()) return Collections.emptyMap();
        return itemRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Item::getId, Function.identity()));
    }

    private ValuationMarketReferenceResponse toResponse(ValuationMarketReference ref, Category cat, Item item) {
        return ValuationMarketReferenceResponse.builder()
                .id(ref.getId())
                .categoryId(ref.getCategoryId())
                .categoryName(cat != null ? cat.getName() : null)
                .itemId(ref.getItemId())
                .itemName(item != null ? item.getName() : null)
                .brand(ref.getBrand())
                .modelKeyword(ref.getModelKeyword())
                .searchKeywords(ref.getSearchKeywords())
                .newRetailPrice(ref.getNewRetailPrice())
                .usedPriceMin(ref.getUsedPriceMin())
                .usedPriceMax(ref.getUsedPriceMax())
                .pricingRegime(ref.getPricingRegime())
                .sourceName(ref.getSourceName())
                .sourceUrl(ref.getSourceUrl())
                .referenceDate(ref.getReferenceDate())
                .notes(ref.getNotes())
                .active(ref.isActive())
                .createdAt(ref.getCreatedAt())
                .updatedAt(ref.getUpdatedAt())
                .build();
    }
}

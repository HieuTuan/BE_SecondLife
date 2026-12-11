package com.secondlife.secondlife.service;

import com.secondlife.secondlife.common.validation.ImageUploadValidator;
import com.secondlife.secondlife.dto.request.PostInitRequest;
import com.secondlife.secondlife.dto.request.UpdateDraftRequest;
import com.secondlife.secondlife.dto.response.PostDto;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.integration.ai.AiChatGateway;
import com.secondlife.secondlife.integration.ai.ListingPhotoContentReview;
import com.secondlife.secondlife.mapper.PostMapper;
import com.secondlife.secondlife.repository.AiChatMessageRepository;
import com.secondlife.secondlife.repository.AiChatSessionRepository;
import com.secondlife.secondlife.repository.CategoryQuestionTemplateRepository;
import com.secondlife.secondlife.repository.CategoryRepository;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.repository.ItemRepository;
import com.secondlife.secondlife.repository.PostRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.service.impl.PostServiceImpl;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostDraftUpdateTest {

    private PostRepository postRepository;
    private ListingAccessService listingAccess;
    private PostMapper postMapper;
    private PostServiceImpl postService;

    @BeforeEach
    void setUp() {
        postRepository = mock(PostRepository.class);
        listingAccess = mock(ListingAccessService.class);
        postMapper = mock(PostMapper.class);

        postService = new PostServiceImpl(
                postRepository,
                mock(UserRepository.class),
                mock(ListingCreditService.class),
                listingAccess,
                mock(AiChatService.class),
                mock(CategoryTemplateService.class),
                mock(CategoryQuestionTemplateRepository.class),
                mock(AiChatSessionRepository.class),
                mock(AiChatMessageRepository.class),
                mock(CategoryRepository.class),
                mock(ItemRepository.class),
                mock(AiChatGateway.class),
                mock(CloudinaryService.class),
                mock(InspectionOrderRepository.class),
                mock(AiChatGateway.class),
                mock(ListingPublicationService.class),
                mock(ListingReviewService.class),
                mock(ListingImageSimilarity.class),
                mock(ListingFingerprint.class),
                5,
                10 * 1024 * 1024L,
                1,
                6,
                postMapper,
                null,
                mock(ImageUploadValidator.class),
                mock(ListingPhotoContentReview.class),
                mock(AiValuationService.class));
    }

    @Test
    void updateDraftPreservesExistingFieldsWhenPartialUpdateOmitsThem() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();

        Post existing = new Post();
        existing.setId(postId);
        existing.setStatus("DRAFT");
        existing.setTitle("Original Title");
        existing.setDescription("Original Description");
        existing.setItemCondition("USED_GOOD");
        existing.setPrice(new BigDecimal("2500000"));
        existing.setShippingWeight(1200);
        existing.setShippingLength(40);
        existing.setShippingWidth(30);
        existing.setShippingHeight(20);

        when(listingAccess.owned(userId, postId, true)).thenReturn(existing);
        when(postRepository.save(any(Post.class))).thenAnswer(inv -> inv.getArgument(0));
        when(postMapper.toResponse(existing)).thenReturn(PostDto.builder().id(postId).build());

        UpdateDraftRequest partial = new UpdateDraftRequest(
                null,
                null,
                null,
                null,
                1500,
                null,
                null,
                null
        );

        postService.updateDraft(userId, postId, partial);

        verify(listingAccess).requireDraft(existing);
        assertEquals("Original Title", existing.getTitle());
        assertEquals("Original Description", existing.getDescription());
        assertEquals("USED_GOOD", existing.getItemCondition());
        assertEquals(new BigDecimal("2500000"), existing.getPrice());
        assertEquals(1500, existing.getShippingWeight());
        assertEquals(40, existing.getShippingLength());
        assertEquals(30, existing.getShippingWidth());
        assertEquals(20, existing.getShippingHeight());
    }

    @Test
    void updateDraftUpdatesNonNullFieldsWithoutAffectingOmittedOnes() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();

        Post existing = new Post();
        existing.setId(postId);
        existing.setStatus("DRAFT");
        existing.setTitle("Old Title");
        existing.setDescription("Old Description");
        existing.setItemCondition("LIKE_NEW");
        existing.setPrice(new BigDecimal("1000000"));

        when(listingAccess.owned(userId, postId, true)).thenReturn(existing);
        when(postRepository.save(any(Post.class))).thenAnswer(inv -> inv.getArgument(0));
        when(postMapper.toResponse(existing)).thenReturn(PostDto.builder().id(postId).build());

        UpdateDraftRequest partial = new UpdateDraftRequest(
                "New Title",
                null,
                null,
                new BigDecimal("1250000"),
                null,
                null,
                null,
                null
        );

        postService.updateDraft(userId, postId, partial);

        assertEquals("New Title", existing.getTitle());
        assertEquals("Old Description", existing.getDescription());
        assertEquals("LIKE_NEW", existing.getItemCondition());
        assertEquals(new BigDecimal("1250000"), existing.getPrice());
    }

    @Test
    void beanValidationEnforcesDraftAndInitShippingBounds() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            assertTrue(validator.validate(new UpdateDraftRequest(
                    "Valid", "Desc", "USED", BigDecimal.ZERO, 1, 1, 1, 1)).isEmpty());
            assertFalse(validator.validate(new UpdateDraftRequest(
                    "a".repeat(256), null, null, null, null, null, null, null)).isEmpty());
            assertFalse(validator.validate(new UpdateDraftRequest(
                    null, "a".repeat(10001), null, null, null, null, null, null)).isEmpty());
            assertFalse(validator.validate(new UpdateDraftRequest(
                    null, null, null, new BigDecimal("-1"), null, null, null, null)).isEmpty());
            assertFalse(validator.validate(new UpdateDraftRequest(
                    null, null, null, null, 0, null, null, null)).isEmpty());

            MockMultipartFile img = new MockMultipartFile("images", "a.jpg", "image/jpeg", new byte[]{1});
            assertTrue(validator.validate(new PostInitRequest(
                    UUID.randomUUID(), null, null, null, List.of(img), "manual", 100, 20, 10, 5)).isEmpty());
            assertFalse(validator.validate(new PostInitRequest(
                    UUID.randomUUID(), null, null, null, List.of(img), "manual", 0, 20, 10, 5)).isEmpty());
        }
    }
}

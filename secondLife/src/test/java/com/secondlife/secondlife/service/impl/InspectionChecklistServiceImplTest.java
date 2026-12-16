package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.dto.request.InspectionChecklistItemRequest;
import com.secondlife.secondlife.dto.request.InspectionChecklistTemplateRequest;
import com.secondlife.secondlife.dto.response.InspectionChecklistResponse;
import com.secondlife.secondlife.entity.Category;
import com.secondlife.secondlife.entity.InspectionChecklistTemplate;
import com.secondlife.secondlife.entity.Item;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.enums.InspectionChecklistStatus;
import com.secondlife.secondlife.enums.InspectionComplexityLevel;
import com.secondlife.secondlife.exception.ConflictException;
import com.secondlife.secondlife.mapper.InspectionChecklistMapper;
import com.secondlife.secondlife.repository.InspectionChecklistTemplateRepository;
import com.secondlife.secondlife.repository.ItemRepository;
import com.secondlife.secondlife.service.InspectionChecklistPricingService;
import com.secondlife.secondlife.service.InspectionGovernanceAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InspectionChecklistServiceImplTest {

    @Mock
    private InspectionChecklistTemplateRepository templates;
    @Mock
    private ItemRepository catalogItems;
    @Mock
    private InspectionGovernanceAccessService access;
    @Mock
    private InspectionChecklistMapper mapper;
    @Mock
    private InspectionChecklistPricingService pricing;

    private InspectionChecklistServiceImpl service;

    private User centerUser;
    private User adminUser;
    private Category category;
    private Item disabledItem;

    @BeforeEach
    void setUp() {
        service = new InspectionChecklistServiceImpl(templates, catalogItems, access, mapper, pricing);

        centerUser = new User();
        centerUser.setId(UUID.randomUUID());

        adminUser = new User();
        adminUser.setId(UUID.randomUUID());

        category = new Category();
        category.setId(UUID.randomUUID());
        category.setName("Ban công & Giặt giũ");

        disabledItem = new Item();
        disabledItem.setId(UUID.randomUUID());
        disabledItem.setName("Bàn ban công");
        disabledItem.setCategory(category);
        disabledItem.setSelectable(true);
        disabledItem.setInspectionSupported(false);
    }

    @Test
    @DisplayName("Chặn Trung tâm gửi đề xuất checklist mới khi Item đã tắt kiểm định")
    void createTemplateRejectsDisabledInspectionItem() {
        when(access.requireCenter(centerUser.getId())).thenReturn(centerUser);
        when(catalogItems.findByIdForUpdate(disabledItem.getId())).thenReturn(Optional.of(disabledItem));

        InspectionChecklistTemplateRequest request = new InspectionChecklistTemplateRequest(
                category.getId(),
                "Checklist Bàn ban công",
                "Mô tả",
                List.of(new InspectionChecklistItemRequest("Ngoại quan", "Kiểm tra khung", true, 1)),
                disabledItem.getId(),
                InspectionComplexityLevel.L1
        );

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.createTemplate(centerUser.getId(), request));
        assertTrue(ex.getMessage().contains("đã tắt kiểm định kỹ thuật"));
        verify(templates, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Chặn Admin phê duyệt đề xuất PENDING_APPROVAL nếu Item đã bị tắt kiểm định sau khi gửi")
    void reviewApproveRejectsWhenItemInspectionWasDisabledLater() {
        UUID templateId = UUID.randomUUID();
        InspectionChecklistTemplate proposal = new InspectionChecklistTemplate();
        proposal.setId(templateId);
        proposal.setCategory(category);
        proposal.setCatalogItem(disabledItem);
        proposal.setCreatedBy(centerUser);
        proposal.setApprovalStatus(InspectionChecklistStatus.PENDING_APPROVAL);
        proposal.setActive(false);

        when(access.requireAdmin(adminUser.getId())).thenReturn(adminUser);
        when(templates.findCatalogItemId(templateId)).thenReturn(Optional.of(disabledItem.getId()));
        when(catalogItems.findByIdForUpdate(disabledItem.getId())).thenReturn(Optional.of(disabledItem));
        when(templates.findByIdForUpdate(templateId)).thenReturn(Optional.of(proposal));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.review(adminUser.getId(), templateId, true, null));
        assertTrue(ex.getMessage().contains("đã tắt kiểm định kỹ thuật"));
        assertEquals(InspectionChecklistStatus.PENDING_APPROVAL, proposal.getApprovalStatus());
        verify(templates, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Vẫn cho phép Admin từ chối đề xuất PENDING_APPROVAL của Item đã tắt kiểm định")
    void reviewRejectSucceedsWhenItemInspectionWasDisabledLater() {
        UUID templateId = UUID.randomUUID();
        InspectionChecklistTemplate proposal = new InspectionChecklistTemplate();
        proposal.setId(templateId);
        proposal.setCategory(category);
        proposal.setCatalogItem(disabledItem);
        proposal.setCreatedBy(centerUser);
        proposal.setApprovalStatus(InspectionChecklistStatus.PENDING_APPROVAL);
        proposal.setActive(false);

        when(access.requireAdmin(adminUser.getId())).thenReturn(adminUser);
        when(templates.findCatalogItemId(templateId)).thenReturn(Optional.of(disabledItem.getId()));
        when(catalogItems.findByIdForUpdate(disabledItem.getId())).thenReturn(Optional.of(disabledItem));
        when(templates.findByIdForUpdate(templateId)).thenReturn(Optional.of(proposal));
        when(templates.saveAndFlush(proposal)).thenReturn(proposal);
        when(mapper.toResponse(proposal)).thenReturn(
                InspectionChecklistResponse.builder()
                        .id(templateId)
                        .itemId(disabledItem.getId())
                        .itemName(disabledItem.getName())
                        .itemInspectionSupported(false)
                        .approvalStatus(InspectionChecklistStatus.REJECTED)
                        .build()
        );

        InspectionChecklistResponse res = service.review(adminUser.getId(), templateId, false, "Item đã tắt kiểm định");
        assertEquals(InspectionChecklistStatus.REJECTED, res.approvalStatus());
        assertEquals(InspectionChecklistStatus.REJECTED, proposal.getApprovalStatus());
        assertFalse(proposal.isActive());
    }
}

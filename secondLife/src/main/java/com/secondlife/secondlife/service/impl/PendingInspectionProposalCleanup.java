package com.secondlife.secondlife.service.impl;

import com.secondlife.secondlife.entity.InspectionOrder;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.enums.InspectionOrderStatus;
import com.secondlife.secondlife.enums.NotificationType;
import com.secondlife.secondlife.repository.InspectionOrderRepository;
import com.secondlife.secondlife.service.NotificationService;

import java.util.List;
import java.util.UUID;

final class PendingInspectionProposalCleanup {

    private PendingInspectionProposalCleanup() {
    }

    static void cancelPendingProposals(
            InspectionOrderRepository inspectionOrderRepository,
            NotificationService notificationService,
            Post post,
            UUID excludeOrderId,
            String cancelNote,
            String notificationMessage) {
        if (inspectionOrderRepository == null || post == null || post.getId() == null) {
            return;
        }
        List<InspectionOrder> pending = inspectionOrderRepository.findPendingProposalsByPostId(post.getId());
        if (pending == null || pending.isEmpty()) {
            return;
        }
        for (InspectionOrder candidate : pending) {
            if (excludeOrderId != null && excludeOrderId.equals(candidate.getId())) {
                continue;
            }
            candidate.setStatus(InspectionOrderStatus.CANCELLED.name());
            candidate.setApprovalDeadline(null);
            candidate.setNote(cancelNote);
            inspectionOrderRepository.save(candidate);
            if (notificationService != null && candidate.getBuyer() != null) {
                notificationService.notify(
                        candidate.getBuyer().getId(),
                        "Đề xuất kiểm định đã tự động hủy",
                        notificationMessage,
                        NotificationType.INSPECTION,
                        candidate.getId(),
                        "INSPECTION_ORDER",
                        "/buyer/inspections/" + candidate.getId());
            }
        }
    }
}

package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.InspectionOrder;
import com.secondlife.secondlife.enums.InspectionScope;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InspectionOrderRepository extends JpaRepository<InspectionOrder, UUID> {

    Optional<InspectionOrder> findByInspectionShippingQuoteId(UUID quoteId);

    Optional<InspectionOrder> findByPreListingQuoteId(UUID quoteId);

    @Query("""
            select o.id from InspectionOrder o where o.post.id = :postId
            and o.inspectionScope = com.secondlife.secondlife.enums.InspectionScope.PRE_LISTING
            and o.status not in ('CANCELLED', 'FAILED', 'PAYMENT_EXPIRED', 'COMPLETED')
            """)
    Optional<UUID> findActivePreListingIdByPostId(@Param("postId") UUID postId);

    boolean existsByPostIdAndInspectionScopeAndStatusIn(UUID postId,
            InspectionScope scope, Collection<String> statuses);

    @Query("select o.post.user.id from InspectionOrder o where o.id = :id")
    Optional<UUID> findOwnerId(@Param("id") UUID id);

    @Query("select o.post.id from InspectionOrder o where o.id = :id")
    Optional<UUID> findPostId(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from InspectionOrder o where o.id = :id or (o.order is not null and o.order.id = :id)")
    Optional<InspectionOrder> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            select distinct i from InspectionOrder i
            join fetch i.post p left join fetch p.images
            left join fetch i.buyer b left join fetch b.profile
            left join fetch i.seller s left join fetch s.profile
            left join fetch i.inspector t left join fetch t.profile
            where i.id in :ids
            """)
    List<InspectionOrder> findFeedInspectionsByIds(@Param("ids") List<UUID> ids);

    List<InspectionOrder> findByInspectorId(UUID inspectorId);

    @EntityGraph(attributePaths = {"post", "buyer.profile", "seller.profile", "inspector.profile"})
    List<InspectionOrder> findByInspectorIdOrderByCreatedAtDesc(UUID inspectorId);

    @EntityGraph(attributePaths = {"post", "buyer.profile", "seller.profile", "inspector.profile"})
    Page<InspectionOrder> findByStatus(String status, Pageable pageable);

    @EntityGraph(attributePaths = {"post", "buyer.profile", "seller.profile", "inspector.profile"})
    Page<InspectionOrder> findByStatusIn(Collection<String> statuses, Pageable pageable);

    @EntityGraph(attributePaths = {"post", "buyer.profile", "seller.profile", "inspector.profile"})
    Page<InspectionOrder> findAll(Pageable pageable);

    @EntityGraph(attributePaths = {"post", "post.user", "buyer.profile", "seller.profile", "inspector.profile", "order", "inspectionCenter.profile"})
    @Query("""
            select o from InspectionOrder o left join o.inspector i left join i.manager m
            where (o.inspectionCenter.id=:centerId or (o.inspectionCenter is null and m.id=:centerId))
              and (:status is null or o.status=:status)
            """)
    Page<InspectionOrder> findVisibleToCenter(@Param("centerId") UUID centerId, @Param("status") String status, Pageable pageable);

    @EntityGraph(attributePaths = {"post", "post.user", "buyer.profile", "seller.profile", "inspector.profile", "order", "inspectionCenter.profile"})
    @Query("select o from InspectionOrder o where o.inspector.id=:inspectorId and (:status is null or o.status=:status)")
    Page<InspectionOrder> findVisibleToInspector(@Param("inspectorId") UUID inspectorId, @Param("status") String status, Pageable pageable);

    @Query(value = """
            SELECT DISTINCT ON (o.post_id) o.post_id AS "postId",
                   o.tamper_seal_id AS "tamperSealId", o.condition_grade AS "conditionGrade",
                   o.order_type AS "inspectionMethod",
                   COALESCE(o.updated_at, o.created_at) AS "inspectedAt"
            FROM inspection_orders o
            WHERE o.post_id IN (:postIds)
              AND (o.status IN ('PASSED', 'DELIVERING_TO_BUYER', 'COMPLETED')
                OR (o.status = 'CANCELLED' AND EXISTS (
                    SELECT 1 FROM inspection_fee_settlements s
                    WHERE s.inspection_order_id = o.id
                      AND s.outcome = 'PASSED_BUYER_DEFAULTED'
                      AND (o.order_type = 'AT_HOME' OR s.return_shipping_settled_at IS NOT NULL)
                )))
              AND NOT EXISTS (
                  SELECT 1 FROM inspection_orders failed
                  WHERE failed.post_id = o.post_id AND failed.status = 'FAILED'
                    AND (failed.created_at, failed.id) > (o.created_at, o.id)
              )
            ORDER BY o.post_id, o.created_at DESC NULLS LAST, o.id DESC
            """, nativeQuery = true)
    List<ListingInspection> findLatestListingInspections(@Param("postIds") Collection<UUID> postIds);

    interface ListingInspection {
        UUID getPostId();

        String getTamperSealId();

        String getConditionGrade();

        String getInspectionMethod();

        Instant getInspectedAt();
    }

    List<InspectionOrder> findAllByPostIdOrderByCreatedAtDesc(UUID postId);

    Optional<InspectionOrder> findFirstByPostIdOrderByCreatedAtDesc(UUID postId);

    Optional<InspectionOrder> findFirstByPostIdAndStatusOrderByCreatedAtDesc(UUID postId, String status);

    default Optional<InspectionOrder> findByPostId(UUID postId) {
        return findFirstByPostIdOrderByCreatedAtDesc(postId);
    }

    Optional<InspectionOrder> findByPostIdAndStatus(UUID postId, String status);

    @Query("SELECT o FROM InspectionOrder o WHERE o.post.id = :postId AND o.status NOT IN ('CANCELLED', 'FAILED', 'PAYMENT_EXPIRED', 'COMPLETED', 'WAITING_SELLER_APPROVAL', 'WAITING_BUYER_APPROVAL', 'WAITING_FEE_PAYMENT') ORDER BY o.createdAt DESC")
    Optional<InspectionOrder> findActiveByPostId(@Param("postId") UUID postId);

    @Query("""
            SELECT COUNT(o) > 0 FROM InspectionOrder o
            WHERE o.post.id = :postId
              AND o.buyer.id = :buyerId
              AND o.status IN ('WAITING_SELLER_APPROVAL', 'WAITING_BUYER_APPROVAL', 'WAITING_FEE_PAYMENT')
            """)
    boolean existsPendingProposalByPostAndBuyer(@Param("postId") UUID postId, @Param("buyerId") UUID buyerId);

    @Query("""
            SELECT COUNT(o) > 0 FROM InspectionOrder o
            WHERE o.post.id = :postId
              AND o.buyer.id = :buyerId
              AND o.status NOT IN ('CANCELLED', 'FAILED', 'PAYMENT_EXPIRED', 'COMPLETED', 'REJECTED')
            """)
    boolean existsOpenInspectionByPostAndBuyer(@Param("postId") UUID postId, @Param("buyerId") UUID buyerId);

    @Query("""
            SELECT COUNT(o) FROM InspectionOrder o
            WHERE o.post.id = :postId
              AND o.status IN ('WAITING_SELLER_APPROVAL', 'WAITING_BUYER_APPROVAL', 'WAITING_FEE_PAYMENT')
              AND (:excludeBuyerId IS NULL OR o.buyer.id <> :excludeBuyerId)
            """)
    long countOtherPendingProposalsByPost(@Param("postId") UUID postId, @Param("excludeBuyerId") UUID excludeBuyerId);

    @Query("""
            SELECT o FROM InspectionOrder o
            WHERE o.post.id = :postId
              AND o.status IN ('WAITING_SELLER_APPROVAL', 'WAITING_BUYER_APPROVAL', 'WAITING_FEE_PAYMENT')
            """)
    List<InspectionOrder> findPendingProposalsByPostId(@Param("postId") UUID postId);

    @Query("""
            select count(o) > 0 from InspectionOrder o
            where o.post.id = :postId
              and (o.status not in ('CANCELLED', 'FAILED', 'PAYMENT_EXPIRED', 'COMPLETED', 'REJECTED')
                or o.appealStatus = com.secondlife.secondlife.enums.InspectionAppealStatus.PENDING_REVIEW)
            """)
    boolean hasOngoingInspection(@Param("postId") UUID postId);

    Optional<InspectionOrder> findByOrderId(UUID orderId);

    @Query(value = """
            SELECT DISTINCT ON (i.order_id) i.order_id AS "orderId", i.id, i.status
            FROM inspection_orders i
            WHERE i.order_id IN (:orderIds)
            ORDER BY i.order_id, i.created_at DESC NULLS LAST, i.id DESC
            """, nativeQuery = true)
    List<LinkedInspectionSummary> findLatestLinkedInspections(@Param("orderIds") Collection<UUID> orderIds);

    interface LinkedInspectionSummary {
        UUID getOrderId();

        UUID getId();

        String getStatus();
    }

    Optional<InspectionOrder> findByTamperSealId(String tamperSealId);

    @EntityGraph(attributePaths = {"post", "buyer.profile", "seller.profile", "inspector.profile"})
    Page<InspectionOrder> findByBuyerIdOrderByCreatedAtDesc(UUID buyerId, Pageable pageable);

    @EntityGraph(attributePaths = {"post", "buyer.profile", "seller.profile", "inspector.profile"})
    Page<InspectionOrder> findBySellerIdOrderByCreatedAtDesc(UUID sellerId, Pageable pageable);

    @Query("SELECT o FROM InspectionOrder o WHERE o.status IN ('WAITING_SELLER_APPROVAL', 'WAITING_BUYER_APPROVAL') AND o.approvalDeadline IS NOT NULL AND o.approvalDeadline < :now")
    List<InspectionOrder> findExpiredApprovalOrders(@Param("now") Instant now);

    @Query("SELECT o FROM InspectionOrder o WHERE o.status = 'WAITING_FEE_PAYMENT' AND o.paymentDeadline IS NOT NULL AND o.paymentDeadline < :now")
    List<InspectionOrder> findExpiredUnpaidOrders(@Param("now") Instant now);

    @Query("SELECT o.id FROM InspectionOrder o WHERE o.status = 'PASSED' AND o.finalPaymentDeadline IS NOT NULL AND o.finalPaymentDeadline < :now AND o.finalPaymentPaidAt IS NULL")
    List<UUID> findExpiredFinalPaymentOrderIds(@Param("now") Instant now);

    @Query("SELECT o FROM InspectionOrder o WHERE o.status = 'FAILED' AND o.appealStatus = com.secondlife.secondlife.enums.InspectionAppealStatus.NONE AND o.reputationPenaltyApplied = false AND o.appealDeadline IS NOT NULL AND o.appealDeadline < :now")
    List<InspectionOrder> findExpiredAppeals(@Param("now") Instant now);

    @Query("""
            SELECT count(o) > 0 FROM InspectionOrder o
            LEFT JOIN o.seller seller
            JOIN o.post post
            LEFT JOIN o.order ord
            WHERE (seller.id = :sellerId OR post.user.id = :sellerId)
              AND (
                o.status NOT IN ('COMPLETED', 'CANCELLED', 'PAYMENT_EXPIRED', 'FAILED', 'REJECTED')
                OR o.appealStatus = com.secondlife.secondlife.enums.InspectionAppealStatus.PENDING_REVIEW
                OR (
                  o.orderType = com.secondlife.secondlife.enums.InspectionOrderType.AT_CENTER
                  AND EXISTS (
                    SELECT s.id FROM Shipment s
                    WHERE s.inspectionOrderId = o.id
                      AND s.leg = 'SELLER_TO_CENTER'
                      AND s.status = 'DELIVERED'
                  )
                  AND NOT EXISTS (
                    SELECT ret.id FROM Shipment ret
                    WHERE ret.inspectionOrderId = o.id
                      AND ret.leg = 'CENTER_TO_SELLER'
                      AND ret.status = 'DELIVERED'
                  )
                  AND (
                    o.inspectionScope = com.secondlife.secondlife.enums.InspectionScope.PRE_LISTING
                    OR (
                      o.status <> 'COMPLETED'
                      AND (ord IS NULL OR ord.status <> com.secondlife.secondlife.enums.OrderStatus.COMPLETED)
                    )
                  )
                )
              )
            """)
    boolean hasActiveOrUnreturnedSellerInspection(@Param("sellerId") UUID sellerId);

    @Query("SELECT o FROM InspectionOrder o WHERE o.videoCleanupStatus = 'ACTIVE' " +
           "AND o.videoRetentionUntil IS NOT NULL AND o.videoRetentionUntil <= :now " +
           "AND (o.videoProofUrl IS NOT NULL OR o.unboxingVideoUrl IS NOT NULL)")
    List<InspectionOrder> findDueForVideoCleanup(@Param("now") Instant now);

    @EntityGraph(attributePaths = {"post", "order", "buyer.profile", "seller.profile", "inspector.profile", "inspectionCenter.profile"})
    @Query("""
            SELECT o FROM InspectionOrder o
            WHERE (:status IS NULL OR o.status = :status)
              AND o.createdAt >= :from
              AND o.createdAt < :to
            ORDER BY o.createdAt DESC
            """)
    Page<InspectionOrder> findForExport(@Param("status") String status,
                                        @Param("from") Instant from,
                                        @Param("to") Instant to,
                                        Pageable pageable);

    long countByBuyerIdAndStatusIn(UUID buyerId, Collection<String> statuses);

    long countByBuyerIdAndCreatedAtAfter(UUID buyerId, Instant since);

    List<InspectionOrder> findByPostIdAndStatusIn(UUID postId, Collection<String> statuses);
}

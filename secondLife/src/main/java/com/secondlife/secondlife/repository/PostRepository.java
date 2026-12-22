package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.config.JpaRepositoryConfiguration.RefreshOperations;
import com.secondlife.secondlife.entity.InspectionOrder;
import com.secondlife.secondlife.entity.Post;
import com.secondlife.secondlife.entity.Shipment;
import com.secondlife.secondlife.enums.InspectionOrderType;
import com.secondlife.secondlife.enums.InspectionScope;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PostRepository extends JpaRepository<Post, UUID>, JpaSpecificationExecutor<Post>, RefreshOperations {
    static Specification<Post> withIds(Collection<UUID> postIds) {
        return (post, query, cb) -> post.get("id").in(postIds);
    }

    static Specification<Post> awaitingHubReturn() {
        return (post, query, cb) -> {
            var pending = query.subquery(Integer.class);
            var inspection = pending.from(InspectionOrder.class);
            var pickedUp = pending.subquery(Integer.class);
            var inbound = pickedUp.from(Shipment.class);
            pickedUp.select(cb.literal(1)).where(
                    cb.equal(inbound.get("inspectionOrderId"), inspection.get("id")),
                    cb.equal(inbound.get("leg"), "SELLER_TO_CENTER"),
                    inbound.get("status").in("PICKED", "DELIVERED"));

            var delivered = pending.subquery(Integer.class);
            var outbound = delivered.from(Shipment.class);
            delivered.select(cb.literal(1)).where(
                    cb.equal(outbound.get("inspectionOrderId"), inspection.get("id")),
                    cb.equal(outbound.get("leg"), "CENTER_TO_SELLER"),
                    cb.equal(outbound.get("status"), "DELIVERED"));

            pending.select(cb.literal(1)).where(
                    cb.equal(inspection.get("post"), post),
                    cb.equal(inspection.get("orderType"), InspectionOrderType.AT_CENTER),
                    cb.equal(inspection.get("inspectionScope"), InspectionScope.BUYER_REQUEST),
                    inspection.get("status").in("FAILED", "CANCELLED"),
                    cb.isNull(inspection.get("order")),
                    cb.exists(pickedUp),
                    cb.not(cb.exists(delivered)));
            return cb.exists(pending);
        };
    }

    default boolean isAwaitingHubReturn(UUID postId) {
        return exists(withIds(List.of(postId)).and(awaitingHubReturn()));
    }

    @EntityGraph(attributePaths = {"images", "category", "item"})
    Optional<Post> findByIdAndStatus(UUID id, String status);
    @Override
    @EntityGraph(attributePaths = {"images", "user", "user.profile", "category", "item"})
    Optional<Post> findById(UUID id);
    @EntityGraph(attributePaths = {"images", "category", "item"})
    @Query("select p from Post p where p.id in :ids")
    List<Post> findAllWithImagesByIdIn(@Param("ids") Collection<UUID> ids);
    @Query("""
            select p.id from Post p where p.id in :ids
            and not exists (select i.id from Item i where i.id = p.itemId and i.selectable = true)
            and exists (select i.id from Item i where i.category.id = p.categoryId and i.selectable = true)
            and not exists (
                select o.id from InspectionOrder o where o.post.id = p.id
                and o.status not in ('CANCELLED', 'FAILED', 'PAYMENT_EXPIRED', 'COMPLETED')
            )
            """)
    List<UUID> findReclassifiableIds(@Param("ids") Collection<UUID> ids);

    @Query("""
            select count(o) > 0 from Order o
            where o.post.id = :postId
              and (o.status not in (
                    com.secondlife.secondlife.enums.OrderStatus.COMPLETED,
                    com.secondlife.secondlife.enums.OrderStatus.CANCELLED)
                or o.escrowStatus in (
                    com.secondlife.secondlife.enums.EscrowStatus.HELD,
                    com.secondlife.secondlife.enums.EscrowStatus.FROZEN))
            """)
    boolean hasUnfinishedOrder(@Param("postId") UUID postId);

    long countByUser_IdAndStatusIn(UUID userId, Collection<String> statuses);
    long countByUser_IdAndPublishedAtAfter(UUID userId, Instant since);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Post p where p.id = :id")
    Optional<Post> findByIdForUpdate(@Param("id") UUID id);

    List<Post> findByUser_IdAndIdNotAndStatusIn(UUID userId, UUID id, Collection<String> statuses);
    @EntityGraph(attributePaths = {"images", "user", "category", "item"})
    List<Post> findByIdNotAndStatusIn(UUID id, Collection<String> statuses);
    Page<Post> findByStatus(String status, Pageable pageable);
    @Query("select p.user.id from Post p where p.id = :id")
    Optional<UUID> findOwnerId(@Param("id") UUID id);

    @Modifying
    @Query("update Post p set p.template = null where p.template.id = :templateId")
    void clearTemplateReference(@Param("templateId") UUID templateId);

    @Transactional(propagation = Propagation.MANDATORY)
    @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(6002256281192384846)", nativeQuery = true)
    void lockForSubmission();

    long countByStatus(String status);

    long countByStatusNot(String status);

    @Query("""
        select p from Post p
        where p.status in ('ACTIVE', 'SOLD')
          and p.price is not null and p.price > 0
          and p.createdAt >= :since
          and p.itemId = :itemId
        order by p.createdAt desc
    """)
    List<Post> findComparableListingsByItem(
            @Param("itemId") UUID itemId,
            @Param("since") Instant since,
            Pageable pageable);

    @Query("""
        select p from Post p
        where p.status in ('ACTIVE', 'SOLD')
          and p.price is not null and p.price > 0
          and p.createdAt >= :since
          and p.categoryId = :categoryId
        order by p.createdAt desc
    """)
    List<Post> findComparableListingsByCategory(
            @Param("categoryId") UUID categoryId,
            @Param("since") Instant since,
            Pageable pageable);
}

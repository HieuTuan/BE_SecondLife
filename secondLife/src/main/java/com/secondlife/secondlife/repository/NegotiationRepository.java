package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.config.JpaRepositoryConfiguration.RefreshOperations;
import com.secondlife.secondlife.entity.Negotiation;
import com.secondlife.secondlife.enums.NegotiationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface NegotiationRepository extends JpaRepository<Negotiation, UUID>, RefreshOperations {

    @Query("SELECT MAX(n.offeredPrice) FROM Negotiation n WHERE n.post.id = :postId AND n.buyer.id = :buyerId AND n.status = com.secondlife.secondlife.enums.NegotiationStatus.REJECTED")
    Optional<BigDecimal> findMaxRejectedPrice(@Param("postId") UUID postId, @Param("buyerId") UUID buyerId);

    @Query("""
            SELECT MAX(n.offeredPrice) FROM Negotiation n
            WHERE n.post.id = :postId AND n.buyer.id = :buyerId
              AND n.status = com.secondlife.secondlife.enums.NegotiationStatus.REJECTED
              AND UPPER(COALESCE(n.proposedByRole, 'BUYER')) = UPPER(:proposedByRole)
            """)
    Optional<BigDecimal> findMaxRejectedPriceByRole(@Param("postId") UUID postId,
                                                    @Param("buyerId") UUID buyerId,
                                                    @Param("proposedByRole") String proposedByRole);

    @Query("""
            SELECT MIN(n.offeredPrice) FROM Negotiation n
            WHERE n.post.id = :postId AND n.buyer.id = :buyerId
              AND n.status = com.secondlife.secondlife.enums.NegotiationStatus.REJECTED
              AND UPPER(COALESCE(n.proposedByRole, 'BUYER')) = UPPER(:proposedByRole)
            """)
    Optional<BigDecimal> findMinRejectedPriceByRole(@Param("postId") UUID postId,
                                                    @Param("buyerId") UUID buyerId,
                                                    @Param("proposedByRole") String proposedByRole);

    @Query("SELECT COUNT(n) FROM Negotiation n WHERE n.post.id = :postId AND n.buyer.id = :buyerId AND n.status = com.secondlife.secondlife.enums.NegotiationStatus.REJECTED")
    long countRejectedNegotiations(@Param("postId") UUID postId, @Param("buyerId") UUID buyerId);

    @Query("""
            SELECT COUNT(n) FROM Negotiation n
            WHERE n.post.id = :postId AND n.buyer.id = :buyerId
              AND n.status = com.secondlife.secondlife.enums.NegotiationStatus.REJECTED
              AND UPPER(COALESCE(n.proposedByRole, 'BUYER')) = UPPER(:proposedByRole)
            """)
    long countRejectedNegotiationsByRole(@Param("postId") UUID postId,
                                         @Param("buyerId") UUID buyerId,
                                         @Param("proposedByRole") String proposedByRole);

    @Query("SELECT COUNT(n) > 0 FROM Negotiation n WHERE n.post.id = :postId AND n.buyer.id = :buyerId AND n.status IN :statuses")
    boolean existsByPostIdAndBuyerIdAndStatusIn(@Param("postId") UUID postId, @Param("buyerId") UUID buyerId, @Param("statuses") List<NegotiationStatus> statuses);

    List<Negotiation> findByPostIdAndBuyerIdAndStatusIn(UUID postId, UUID buyerId, List<NegotiationStatus> statuses);

    // Fetch inverse User.profile associations too; Hibernate otherwise issues a query per user.
    @EntityGraph(attributePaths = {"post", "post.user", "post.user.profile", "buyer", "buyer.profile"})
    Page<Negotiation> findByBuyerId(UUID buyerId, Pageable pageable);

    @EntityGraph(attributePaths = {"post", "post.user", "post.user.profile", "buyer", "buyer.profile"})
    Page<Negotiation> findByPostUserId(UUID sellerId, Pageable pageable);

    List<Negotiation> findByPostIdAndStatus(UUID postId, NegotiationStatus status);

    List<Negotiation> findByStatusAndExpiredAtBefore(NegotiationStatus status, Instant time);

    @Query("""
            SELECT n.id AS id, n.post.id AS postId, n.buyer.id AS buyerId,
                   n.status AS status, n.offeredPrice AS offeredPrice,
                   n.proposedByRole AS proposedByRole, n.expiredAt AS expiredAt
            FROM Negotiation n WHERE n.id IN :ids
            """)
    List<ChatOfferState> findChatOfferStates(@Param("ids") Collection<UUID> ids);

    long countByBuyerIdAndStatusAndExpiredAtAfter(UUID buyerId, NegotiationStatus status, Instant now);

    long countByBuyerIdAndCreatedAtAfter(UUID buyerId, Instant since);

    List<Negotiation> findByPostIdAndStatusIn(UUID postId, Collection<NegotiationStatus> statuses);

    interface ChatOfferState {
        UUID getId();
        UUID getPostId();
        UUID getBuyerId();
        NegotiationStatus getStatus();
        BigDecimal getOfferedPrice();
        String getProposedByRole();
        Instant getExpiredAt();
    }
}

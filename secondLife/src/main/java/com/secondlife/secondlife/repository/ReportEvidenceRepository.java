package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.ReportEvidenceUpload;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ReportEvidenceRepository extends JpaRepository<ReportEvidenceUpload, UUID> {
    record Upload(UUID ownerId, UUID reportId, String storageId, String contentType) { }

    @Modifying
    @Query(value = """
            INSERT INTO report_evidence_uploads(id,owner_id,storage_id,content_type,size_bytes)
            VALUES (:id,:ownerId,:storageId,:contentType,:sizeBytes)
            """, nativeQuery = true)
    void saveUpload(@Param("id") UUID id, @Param("ownerId") UUID ownerId, @Param("storageId") String storageId,
            @Param("contentType") String contentType, @Param("sizeBytes") long sizeBytes);

    @Query("select u.ownerId from ReportEvidenceUpload u where u.id=:evidenceId")
    Optional<UUID> findOwnerId(@Param("evidenceId") UUID evidenceId);

    @Modifying
    @Query(value = "UPDATE report_evidence_uploads SET report_id=:reportId WHERE id=:evidenceId AND owner_id=:ownerId AND report_id IS NULL", nativeQuery = true)
    int attachToReport(@Param("evidenceId") UUID evidenceId, @Param("ownerId") UUID ownerId, @Param("reportId") UUID reportId);

    @Modifying
    @Query(value = """
            UPDATE report_evidence_uploads
            SET shipment_id = :shipmentId
            WHERE id = :evidenceId
              AND owner_id = :ownerId
              AND report_id IS NULL
              AND (shipment_id IS NULL OR shipment_id = :shipmentId)
            """, nativeQuery = true)
    int attachToShipment(@Param("evidenceId") UUID evidenceId, @Param("ownerId") UUID ownerId, @Param("shipmentId") UUID shipmentId);

    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM report_evidence_uploads u
                JOIN shipments s ON s.id = u.shipment_id
                LEFT JOIN inspection_orders io ON io.id = s.inspection_order_id
                WHERE u.id = :evidenceId
                  AND (
                      :reviewer = TRUE
                      OR s.seller_id = :actorId
                      OR s.buyer_id = :actorId
                      OR io.inspection_center_id = :actorId
                  )
            )
            """, nativeQuery = true)
    boolean isReadableShipmentEvidence(@Param("evidenceId") UUID evidenceId, @Param("actorId") UUID actorId, @Param("reviewer") boolean reviewer);

    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM report_evidence_uploads u
                JOIN user_reports r ON r.id = u.report_id AND r.reporter_id = u.owner_id
                WHERE u.id = :evidenceId AND r.seller_id = :sellerId AND r.order_id IS NOT NULL
            )
            """, nativeQuery = true)
    boolean isInitialBuyerEvidenceForSeller(@Param("evidenceId") UUID evidenceId, @Param("sellerId") UUID sellerId);

    Optional<Upload> findUploadById(UUID evidenceId);
}

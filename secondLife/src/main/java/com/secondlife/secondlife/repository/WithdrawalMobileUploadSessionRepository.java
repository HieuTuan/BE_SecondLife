package com.secondlife.secondlife.repository;

import com.secondlife.secondlife.entity.WithdrawalMobileUploadSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface WithdrawalMobileUploadSessionRepository extends JpaRepository<WithdrawalMobileUploadSession, String> {
    Optional<WithdrawalMobileUploadSession> findByIdAndRetainUntilGreaterThanEqual(String id, Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<WithdrawalMobileUploadSession> findByTokenHashAndRetainUntilGreaterThanEqual(String tokenHash, Instant now);

    @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(hashtextextended(cast(:withdrawalId as text), 144012))",
            nativeQuery = true)
    void lockRegistration(@Param("withdrawalId") UUID withdrawalId);

    @Modifying
    @Query("""
            delete from WithdrawalMobileUploadSession s where s.withdrawalId = :withdrawalId
                and s.actorId = :actorId and s.purpose = :purpose and s.status <> 'UPLOADED'
            """)
    void deleteReplacedSessions(UUID withdrawalId, UUID actorId, String purpose);

    @Modifying(clearAutomatically = true)
    @Query("""
            update WithdrawalMobileUploadSession s set s.status = 'EXPIRED', s.tokenHash = null
            where s.id = :id and s.status = 'PENDING' and s.expiresAt < :now
            """)
    int expirePendingSession(String id, Instant now);

    @Modifying
    @Query(value = """
            WITH expired AS (
                SELECT id FROM withdrawal_mobile_upload_sessions
                WHERE retain_until < :now ORDER BY retain_until, id LIMIT 500 FOR UPDATE SKIP LOCKED
            )
            DELETE FROM withdrawal_mobile_upload_sessions WHERE id IN (SELECT id FROM expired)
            """, nativeQuery = true)
    void purgeExpiredSessions(@Param("now") Instant now);
}

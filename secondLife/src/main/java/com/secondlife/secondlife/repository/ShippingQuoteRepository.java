package com.secondlife.secondlife.repository;
import com.secondlife.secondlife.entity.ShippingQuote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
public interface ShippingQuoteRepository extends JpaRepository<ShippingQuote,UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select q from ShippingQuote q where q.id=:id")
    Optional<ShippingQuote> findByIdForUpdate(@Param("id") UUID id);
    @Query(value = "SELECT leg FROM shipping_quotes WHERE id=:quoteId", nativeQuery = true)
    Optional<String> findShippingQuoteLeg(@Param("quoteId") UUID quoteId);
}

package com.secondlife.secondlife.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public final class FinanceFormatUtils {

    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final DateTimeFormatter SEPAY_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private FinanceFormatUtils() {
    }

    public static BigDecimal scaleMoney(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }

    public static String trimToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static String maskAccountNumber(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() <= 4) {
            return "****" + trimmed;
        }
        return "****" + trimmed.substring(trimmed.length() - 4);
    }

    public static Instant parseSepayOccurredAt(String transactionDate) {
        return parseSepayOccurredAt(transactionDate, Clock.systemUTC());
    }

    public static Instant parseSepayOccurredAt(String transactionDate, Clock clock) {
        Instant fallback = clock != null ? clock.instant() : Instant.now();
        if (transactionDate == null || transactionDate.isBlank()) {
            return fallback;
        }
        String trimmed = transactionDate.trim();
        try {
            return Instant.parse(trimmed);
        } catch (Exception ignored) {
            try {
                return LocalDateTime.parse(trimmed, SEPAY_DATE_FORMAT).atZone(VN_ZONE).toInstant();
            } catch (Exception ignoredAgain) {
                return fallback;
            }
        }
    }
}

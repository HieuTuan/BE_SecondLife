package com.secondlife.secondlife.enums;

import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public enum PolicyAudience {
    ALL_USERS,
    BUYER,
    SELLER,
    INSPECTOR,
    INSPECTION_CENTER,
    STAFF;

    private static final Set<String> ALL_USER_ROLE_CODES = Set.of(
            "BUYER",
            "SELLER",
            "INSPECTOR",
            "INSPECTION_CENTER"
    );

    public boolean matchesRoles(Collection<String> roleCodes) {
        if (roleCodes == null || roleCodes.isEmpty()) {
            return false;
        }
        Set<String> normalized = roleCodes.stream()
                .filter(code -> code != null && !code.isBlank())
                .map(code -> {
                    String upper = code.trim().toUpperCase(Locale.ROOT);
                    return upper.startsWith("ROLE_") ? upper.substring(5) : upper;
                })
                .collect(Collectors.toSet());

        return switch (this) {
            case ALL_USERS -> normalized.stream().anyMatch(ALL_USER_ROLE_CODES::contains);
            case BUYER -> normalized.contains("BUYER");
            case SELLER -> normalized.contains("SELLER");
            case INSPECTOR -> normalized.contains("INSPECTOR");
            case INSPECTION_CENTER -> normalized.contains("INSPECTION_CENTER");
            case STAFF -> normalized.contains("STAFF");
        };
    }

    public Set<String> targetRoleCodes() {
        return switch (this) {
            case ALL_USERS -> ALL_USER_ROLE_CODES;
            case BUYER -> Set.of("BUYER");
            case SELLER -> Set.of("SELLER");
            case INSPECTOR -> Set.of("INSPECTOR");
            case INSPECTION_CENTER -> Set.of("INSPECTION_CENTER");
            case STAFF -> Set.of("STAFF");
        };
    }
}

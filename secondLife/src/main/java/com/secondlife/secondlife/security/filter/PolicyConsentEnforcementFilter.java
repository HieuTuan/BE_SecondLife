package com.secondlife.secondlife.security.filter;

import com.secondlife.secondlife.dto.response.PolicyAcceptanceStatusResponse;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.PolicyService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Component
public class PolicyConsentEnforcementFilter extends OncePerRequestFilter {

    private final PolicyService policyService;
    private final ObjectMapper objectMapper;

    @Value("${app.policy.enforcement.enabled:true}")
    private boolean enforcementEnabled = true;

    public PolicyConsentEnforcementFilter(PolicyService policyService, ObjectMapper objectMapper) {
        this.policyService = policyService;
        this.objectMapper = objectMapper;
    }

    public void setEnforcementEnabled(boolean enforcementEnabled) {
        this.enforcementEnabled = enforcementEnabled;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enforcementEnabled) {
            return true;
        }
        String method = request.getMethod();
        if (HttpMethod.OPTIONS.matches(method)) {
            return true;
        }

        String uri = request.getRequestURI();
        if (uri == null || isExemptPath(uri)) {
            return true;
        }

        if (HttpMethod.GET.matches(method) && isSafeReadOnlyPath(uri)) {
            return true;
        }

        return false;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof CustomUserDetails userDetails)) {
            filterChain.doFilter(request, response);
            return;
        }

        Set<String> roleCodes = extractRoleCodes(userDetails);
        // Never lock out System Admins from platform governance or emergency recovery
        if (roleCodes.contains("ADMIN")) {
            filterChain.doFilter(request, response);
            return;
        }

        List<PolicyAcceptanceStatusResponse> pendingMandatory =
                policyService.getPendingMandatoryPoliciesFast(userDetails.getId(), roleCodes);
        if (pendingMandatory == null || pendingMandatory.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        log.debug("Blocking request {} {} for user {} due to {} pending mandatory policy(ies)",
                request.getMethod(), request.getRequestURI(), userDetails.getId(), pendingMandatory.size());

        response.setStatus(HttpStatus.PRECONDITION_REQUIRED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("code", "POLICY_ACCEPTANCE_REQUIRED");
        body.put("message", "Bạn cần đọc và xác nhận đồng ý với Điều khoản và Chính sách hiện hành trước khi tiếp tục.");
        body.put("path", request.getRequestURI());
        body.put("pendingPolicies", pendingMandatory);
        body.put("timestamp", Instant.now().toString());

        objectMapper.writeValue(response.getOutputStream(), body);
    }

    private static Set<String> extractRoleCodes(CustomUserDetails userDetails) {
        if (userDetails.getAuthorities() == null) {
            return Set.of();
        }
        return userDetails.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(auth -> auth != null && auth.startsWith("ROLE_"))
                .map(auth -> auth.substring(5))
                .collect(Collectors.toSet());
    }

    private static boolean isExemptPath(String uri) {
        return matchesPrefix(uri, "/api/auth")
                || matchesPrefix(uri, "/api/v1/policies")
                || uri.equals("/api/v1/health")
                || uri.equals("/health")
                || matchesPrefix(uri, "/ws")
                || matchesPrefix(uri, "/api/v1/webhooks")
                || matchesPrefix(uri, "/api/v1/payment-callbacks")
                || uri.equals("/api/v1/shipping/lalamove/callback")
                || matchesPrefix(uri, "/api/v1/wallets/withdrawals/mobile-upload")
                || matchesPrefix(uri, "/swagger-ui")
                || uri.equals("/swagger-ui.html")
                || matchesPrefix(uri, "/v3/api-docs")
                || uri.equals("/error");
    }

    private static boolean isSafeReadOnlyPath(String uri) {
        return uri.equals("/api/v1/users/me")
                || matchesPrefix(uri, "/api/v1/orders")
                || matchesPrefix(uri, "/api/v1/wallets")
                || matchesPrefix(uri, "/api/v1/notifications")
                || matchesPrefix(uri, "/api/v1/me/bank-accounts");
    }

    private static boolean matchesPrefix(String uri, String prefix) {
        return uri.equals(prefix) || uri.startsWith(prefix + "/");
    }
}

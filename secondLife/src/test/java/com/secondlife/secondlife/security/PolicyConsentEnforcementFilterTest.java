package com.secondlife.secondlife.security;

import com.secondlife.secondlife.dto.request.AcceptPolicyRequest;
import com.secondlife.secondlife.entity.PolicyVersion;
import com.secondlife.secondlife.entity.Role;
import com.secondlife.secondlife.entity.User;
import com.secondlife.secondlife.entity.UserPolicyAcceptance;
import com.secondlife.secondlife.enums.AccountStatus;
import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyType;
import com.secondlife.secondlife.enums.PolicyVersionStatus;
import com.secondlife.secondlife.repository.PolicyVersionAuditRepository;
import com.secondlife.secondlife.repository.PolicyVersionRepository;
import com.secondlife.secondlife.repository.UserPolicyAcceptanceEventRepository;
import com.secondlife.secondlife.repository.UserPolicyAcceptanceRepository;
import com.secondlife.secondlife.repository.UserRepository;
import com.secondlife.secondlife.security.filter.PolicyConsentEnforcementFilter;
import com.secondlife.secondlife.security.userdetails.CustomUserDetails;
import com.secondlife.secondlife.service.impl.PolicyServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PolicyConsentEnforcementFilterTest {

    @Mock private PolicyVersionRepository policyVersionRepository;
    @Mock private UserPolicyAcceptanceRepository acceptanceRepository;
    @Mock private UserPolicyAcceptanceEventRepository eventRepository;
    @Mock private UserRepository userRepository;
    @Mock private PolicyVersionAuditRepository auditRepository;

    private PolicyServiceImpl policyService;
    private PolicyConsentEnforcementFilter filter;
    private ObjectMapper objectMapper;

    private PolicyVersion generalTos;
    private PolicyVersion sellerTerms;
    private PolicyVersion inspectorTerms;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        policyService = new PolicyServiceImpl(
                policyVersionRepository,
                acceptanceRepository,
                eventRepository,
                userRepository,
                auditRepository
        );
        filter = new PolicyConsentEnforcementFilter(policyService, objectMapper);
        filter.setEnforcementEnabled(true);

        generalTos = activePolicy(PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "1.0.0", true, true);
        sellerTerms = activePolicy(PolicyType.SELLER_TERMS, PolicyAudience.SELLER, "1.0.0", true, true);
        inspectorTerms = activePolicy(PolicyType.INSPECTOR_TERMS, PolicyAudience.INSPECTOR, "1.0.0", true, true);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void whenMandatoryPolicyUnaccepted_ShouldReturn428AndAllowAfterAcceptance() throws Exception {
        User buyer = userWithRoles("buyer@secondlife.vn", "BUYER");
        authenticate(buyer);

        List<UserPolicyAcceptance> storedAcceptances = new ArrayList<>();
        when(policyVersionRepository.findByStatus(PolicyVersionStatus.ACTIVE)).thenReturn(List.of(generalTos));
        when(acceptanceRepository.findAllByUserIdWithPolicyVersion(buyer.getId())).thenAnswer(inv -> List.copyOf(storedAcceptances));

        // Mutating business endpoint -> 428 Precondition Required
        MockHttpServletResponse blockedRes = runFilter("POST", "/api/v1/orders");
        assertEquals(428, blockedRes.getStatus());
        JsonNode json = objectMapper.readTree(blockedRes.getContentAsString());
        assertFalse(json.get("success").asBoolean());
        assertEquals("POLICY_ACCEPTANCE_REQUIRED", json.get("code").asText());
        assertEquals(1, json.get("pendingPolicies").size());
        assertEquals(generalTos.getId().toString(), json.get("pendingPolicies").get(0).get("activePolicyVersionId").asText());

        // User accepts policy -> evicts consent cache
        when(policyVersionRepository.findById(generalTos.getId())).thenReturn(Optional.of(generalTos));
        when(userRepository.findByIdWithAuthorities(buyer.getId())).thenReturn(Optional.of(buyer));
        when(acceptanceRepository.findByUserIdAndPolicyVersionId(buyer.getId(), generalTos.getId())).thenReturn(Optional.empty());
        when(acceptanceRepository.saveAndFlush(any(UserPolicyAcceptance.class))).thenAnswer(inv -> {
            UserPolicyAcceptance acc = inv.getArgument(0);
            storedAcceptances.add(acc);
            return acc;
        });
        when(acceptanceRepository.findHistoryByUserIdAndScope(
                buyer.getId(), PolicyType.TERMS_OF_SERVICE, PolicyAudience.ALL_USERS, "vi"))
                .thenAnswer(inv -> List.copyOf(storedAcceptances));

        policyService.acceptCurrentPolicy(buyer.getId(),
                new AcceptPolicyRequest(generalTos.getId(), true, "WEB", "POLICY_UPDATE"));

        // Now request passes through filter -> 200 OK
        MockHttpServletResponse allowedRes = runFilter("POST", "/api/v1/orders");
        assertEquals(200, allowedRes.getStatus());
    }

    @Test
    void exemptPathsSafeReadViewsAndAdminRole_ShouldBypassEnforcement() throws Exception {
        User buyer = userWithRoles("buyer@secondlife.vn", "BUYER");
        authenticate(buyer);
        lenient().when(policyVersionRepository.findByStatus(PolicyVersionStatus.ACTIVE)).thenReturn(List.of(generalTos));
        lenient().when(acceptanceRepository.findAllByUserIdWithPolicyVersion(buyer.getId())).thenReturn(List.of());

        // Public, auth, policy, webhook & health paths
        for (String[] req : List.of(
                new String[]{"GET", "/api/v1/policies/current"},
                new String[]{"POST", "/api/v1/policies/acceptance"},
                new String[]{"POST", "/api/auth/logout"},
                new String[]{"POST", "/api/v1/webhooks/sepay"},
                new String[]{"POST", "/api/v1/payment-callbacks/mock"},
                new String[]{"POST", "/api/v1/shipping/lalamove/callback"},
                new String[]{"POST", "/api/v1/wallets/withdrawals/mobile-upload/token123"},
                new String[]{"GET", "/api/v1/health"},
                // Safe read-only self/existing-asset views
                new String[]{"GET", "/api/v1/users/me"},
                new String[]{"GET", "/api/v1/orders/123"},
                new String[]{"GET", "/api/v1/wallets/me"},
                new String[]{"GET", "/api/v1/notifications"},
                new String[]{"GET", "/api/v1/me/bank-accounts"}
        )) {
            MockHttpServletResponse res = runFilter(req[0], req[1]);
            assertEquals(200, res.getStatus(), "Expected bypass for " + req[0] + " " + req[1]);
        }

        // ROLE_ADMIN is always exempt (never lock out system admin)
        User admin = userWithRoles("admin@secondlife.vn", "ADMIN");
        authenticate(admin);
        MockHttpServletResponse adminRes = runFilter("POST", "/api/v1/admin/policies/versions/draft");
        assertEquals(200, adminRes.getStatus());
    }

    @Test
    void multiRoleBuyerSeller_ShouldBeBlockedWhenSellerTermsPublished_WhilePureBuyerIsNot() throws Exception {
        User pureBuyer = userWithRoles("pure-buyer@secondlife.vn", "BUYER");
        User buyerSeller = userWithRoles("buyer-seller@secondlife.vn", "BUYER", "SELLER");

        UserPolicyAcceptance buyerTosAcc = acceptance(pureBuyer, generalTos);
        UserPolicyAcceptance sellerTosAcc = acceptance(buyerSeller, generalTos);

        when(policyVersionRepository.findByStatus(PolicyVersionStatus.ACTIVE)).thenReturn(List.of(generalTos, sellerTerms));
        when(acceptanceRepository.findAllByUserIdWithPolicyVersion(pureBuyer.getId())).thenReturn(List.of(buyerTosAcc));
        when(acceptanceRepository.findAllByUserIdWithPolicyVersion(buyerSeller.getId())).thenReturn(List.of(sellerTosAcc));

        // Pure buyer accepted generalTos -> NOT blocked by SELLER_TERMS
        authenticate(pureBuyer);
        assertEquals(200, runFilter("POST", "/api/v1/orders").getStatus());

        // Multi-role BUYER+SELLER accepted generalTos, NOT sellerTerms -> blocked (428)
        authenticate(buyerSeller);
        MockHttpServletResponse res = runFilter("POST", "/api/v1/posts");
        assertEquals(428, res.getStatus());
        JsonNode json = objectMapper.readTree(res.getContentAsString());
        assertEquals("SELLER_TERMS", json.get("pendingPolicies").get(0).get("policyType").asText());
    }

    @Test
    void inspectorAudienceIsolation_ShouldBlockInspectorAndNeverBlockInspectionCenter() throws Exception {
        User inspector = userWithRoles("inspector@secondlife.vn", "INSPECTOR");
        User inspectionCenter = userWithRoles("center@secondlife.vn", "INSPECTION_CENTER");

        when(policyVersionRepository.findByStatus(PolicyVersionStatus.ACTIVE)).thenReturn(List.of(inspectorTerms));
        when(acceptanceRepository.findAllByUserIdWithPolicyVersion(inspector.getId())).thenReturn(List.of());

        // INSPECTOR must accept INSPECTOR_TERMS -> 428
        authenticate(inspector);
        assertEquals(428, runFilter("POST", "/api/v1/inspections/123/submit").getStatus());

        // INSPECTION_CENTER does NOT match INSPECTOR audience -> 200
        authenticate(inspectionCenter);
        assertEquals(200, runFilter("POST", "/api/v1/inspection-centers/123/assign").getStatus());
    }

    @Test
    void nonMandatoryPolicy_ShouldNeverBlockRequests() throws Exception {
        PolicyVersion optionalPrivacy = activePolicy(PolicyType.PRIVACY_POLICY, PolicyAudience.ALL_USERS, "1.0.0", false, false);
        User buyer = userWithRoles("buyer@secondlife.vn", "BUYER");
        authenticate(buyer);

        when(policyVersionRepository.findByStatus(PolicyVersionStatus.ACTIVE)).thenReturn(List.of(optionalPrivacy));

        assertEquals(200, runFilter("POST", "/api/v1/orders").getStatus());
    }

    private MockHttpServletResponse runFilter(String method, String uri) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return response;
    }

    private static void authenticate(User user) {
        CustomUserDetails details = new CustomUserDetails(user);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private static User userWithRoles(String email, String... roleCodes) throws Exception {
        User u = new User(email, "hash", AccountStatus.ACTIVE);
        Field idField = User.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(u, UUID.randomUUID());
        for (String code : roleCodes) {
            u.addRole(new Role(code, code, code));
        }
        return u;
    }

    private static PolicyVersion activePolicy(
            PolicyType type,
            PolicyAudience audience,
            String version,
            boolean mandatory,
            boolean requiresReacceptance
    ) {
        PolicyVersion p = new PolicyVersion();
        p.setId(UUID.randomUUID());
        p.setPolicyType(type);
        p.setAudience(audience);
        p.setLanguage("vi");
        p.setTitle(type.name() + " " + version);
        p.setVersion(version);
        p.setContentMarkdown("# " + type.name());
        p.setContentHash(PolicyServiceImpl.sha256Hex(p.getContentMarkdown()));
        p.setStatus(PolicyVersionStatus.ACTIVE);
        p.setMandatoryAcceptance(mandatory);
        p.setRequiresReacceptance(requiresReacceptance);
        p.setPublishedAt(Instant.now());
        return p;
    }

    private static UserPolicyAcceptance acceptance(User user, PolicyVersion version) {
        UserPolicyAcceptance acc = new UserPolicyAcceptance();
        acc.setId(UUID.randomUUID());
        acc.setUser(user);
        acc.setPolicyVersion(version);
        acc.setFirstAcceptedAt(Instant.now());
        acc.setLastConfirmedAt(Instant.now());
        return acc;
    }
}

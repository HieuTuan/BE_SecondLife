package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.config.SecurityConfig;
import com.secondlife.secondlife.dto.response.PolicyConsentStatsResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionAuditResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionResponse;
import com.secondlife.secondlife.dto.response.PolicyVersionSummaryResponse;
import com.secondlife.secondlife.enums.PolicyAudience;
import com.secondlife.secondlife.enums.PolicyAuditAction;
import com.secondlife.secondlife.enums.PolicyType;
import com.secondlife.secondlife.enums.PolicyVersionStatus;
import com.secondlife.secondlife.exception.GlobalExceptionHandler;
import com.secondlife.secondlife.security.CurrentUserProvider;
import com.secondlife.secondlife.security.authentication.AccessTokenAuthenticator;
import com.secondlife.secondlife.security.filter.InspectionSealRateLimitingFilter;
import com.secondlife.secondlife.security.filter.PolicyConsentEnforcementFilter;
import com.secondlife.secondlife.security.handler.RestAccessDeniedHandler;
import com.secondlife.secondlife.security.handler.RestAuthenticationEntryPoint;
import com.secondlife.secondlife.security.jwt.JwtAuthenticationFilter;
import com.secondlife.secondlife.service.PolicyService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminPolicyControllerSecurityTest {

    private static final String BASE = "/api/v1/admin/policies";
    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID VERSION_ID = UUID.randomUUID();

    private AnnotationConfigWebApplicationContext context;
    private PolicyService policyService;
    private CurrentUserProvider currentUserProvider;
    private MockMvc mvc;

    @Configuration
    @EnableWebMvc
    @EnableMethodSecurity
    @Import(SecurityConfig.class)
    static class Config implements WebMvcConfigurer {
        @Bean PolicyService policyService() { return mock(PolicyService.class); }
        @Bean CurrentUserProvider currentUserProvider() { return mock(CurrentUserProvider.class); }
        @Bean AdminPolicyController adminPolicyController(PolicyService policyService, CurrentUserProvider currentUserProvider) {
            return new AdminPolicyController(policyService, currentUserProvider);
        }
        @Bean JwtAuthenticationFilter jwt() { return new JwtAuthenticationFilter(mock(AccessTokenAuthenticator.class)); }
        @Bean InspectionSealRateLimitingFilter seals() { return new InspectionSealRateLimitingFilter(); }
        @Bean PolicyConsentEnforcementFilter policyFilter(PolicyService policyService) {
            PolicyConsentEnforcementFilter filter = new PolicyConsentEnforcementFilter(policyService, new ObjectMapper());
            filter.setEnforcementEnabled(true);
            return filter;
        }
        @Bean RestAuthenticationEntryPoint unauthorized() { return new RestAuthenticationEntryPoint(new ObjectMapper()); }
        @Bean RestAccessDeniedHandler forbidden() { return new RestAccessDeniedHandler(new ObjectMapper()); }
        @Bean GlobalExceptionHandler errors() { return new GlobalExceptionHandler(); }
        @Bean UserDetailsService users() { return mock(UserDetailsService.class); }

        @Override
        public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
            resolvers.add(new PageableHandlerMethodArgumentResolver());
            resolvers.add(new AuthenticationPrincipalArgumentResolver());
        }
    }

    @BeforeAll
    void setup() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test-cors", Map.of(
                "app.cors.allowed-origins", "http://localhost:3000",
                "app.cors.allowed-methods", "GET,POST,PUT,PATCH,DELETE,OPTIONS",
                "app.cors.allowed-headers", "*",
                "app.cors.allow-credentials", "true",
                "app.cors.max-age-seconds", "3600")));
        context.register(Config.class);
        context.refresh();
        policyService = context.getBean(PolicyService.class);
        currentUserProvider = context.getBean(CurrentUserProvider.class);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterAll
    void close() {
        context.close();
    }

    @BeforeEach
    void resetMocks() {
        reset(policyService, currentUserProvider);
        lenient().when(currentUserProvider.resolveUserId(any())).thenReturn(ADMIN_ID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"LIST", "CREATE_DRAFT", "PUBLISH", "STATS", "AUDITS"})
    void unauthenticatedRequests_ShouldReturn401(String action) throws Exception {
        mvc.perform(buildRequest(action)).andExpect(status().isUnauthorized());
        verifyNoInteractions(policyService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"LIST", "CREATE_DRAFT", "PUBLISH", "STATS", "AUDITS"})
    void buyerStaffOrPartialAdmin_ShouldReturn403(String action) throws Exception {
        mvc.perform(buildRequest(action).with(user("buyer").roles("BUYER")))
                .andExpect(status().isForbidden());
        mvc.perform(buildRequest(action).with(user("staff").roles("STAFF")))
                .andExpect(status().isForbidden());
        mvc.perform(buildRequest(action).with(user("admin-no-perm").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mvc.perform(buildRequest(action).with(user("staff-with-perm").authorities(
                        new SimpleGrantedAuthority("ROLE_STAFF"),
                        new SimpleGrantedAuthority("ADMIN_CONFIG_MANAGE"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(policyService);
    }

    @Test
    void adminWithConfigManagePermission_ShouldAccessAllPolicyEndpoints() throws Exception {
        PolicyVersionResponse draftDto = new PolicyVersionResponse(
                VERSION_ID, PolicyType.SELLER_TERMS, PolicyAudience.SELLER, "vi",
                "Seller Terms", "1.0.0", "# Seller Terms", "hash1", PolicyVersionStatus.DRAFT,
                true, true, "Initial", null, null, null, null,
                ADMIN_ID, ADMIN_ID, null, null, null, 0L, Instant.now(), Instant.now()
        );
        PolicyVersionSummaryResponse summaryDto = new PolicyVersionSummaryResponse(
                VERSION_ID, PolicyType.SELLER_TERMS, PolicyAudience.SELLER, "vi",
                "Seller Terms", "1.0.0", "hash1", PolicyVersionStatus.DRAFT,
                true, true, "Initial", null, null, null, null, 0L, Instant.now(), Instant.now()
        );
        PolicyConsentStatsResponse statsDto = new PolicyConsentStatsResponse(
                VERSION_ID, PolicyType.SELLER_TERMS, PolicyAudience.SELLER, "vi", "1.0.0",
                PolicyVersionStatus.ACTIVE, 10, 8, 2, 1, 80.0, Map.of("SELLER", 8L), Map.of("WEB", 8L)
        );
        PolicyVersionAuditResponse auditDto = new PolicyVersionAuditResponse(
                UUID.randomUUID(), VERSION_ID, PolicyType.SELLER_TERMS, "1.0.0",
                PolicyAuditAction.CREATE_DRAFT, ADMIN_ID, null, "{}", null, Instant.now()
        );

        when(policyService.listAdminVersions(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(summaryDto), 0, 20, 1, 1, true));
        when(policyService.createDraft(eq(ADMIN_ID), any())).thenReturn(draftDto);
        when(policyService.publishVersion(eq(ADMIN_ID), eq(VERSION_ID), any())).thenReturn(draftDto);
        when(policyService.getConsentStats(VERSION_ID)).thenReturn(statsDto);
        when(policyService.listAudits(any(), any()))
                .thenReturn(new PageResponse<>(List.of(auditDto), 0, 20, 1, 1, true));

        mvc.perform(asAuthorizedAdmin(buildRequest("LIST")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].id").value(VERSION_ID.toString()));

        mvc.perform(asAuthorizedAdmin(buildRequest("CREATE_DRAFT")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(VERSION_ID.toString()));

        mvc.perform(asAuthorizedAdmin(buildRequest("PUBLISH")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mvc.perform(asAuthorizedAdmin(buildRequest("STATS")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completionPercentage").value(80.0));

        mvc.perform(asAuthorizedAdmin(buildRequest("AUDITS")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].action").value("CREATE_DRAFT"));
    }

    private MockHttpServletRequestBuilder buildRequest(String action) {
        return switch (action) {
            case "LIST" -> get(BASE + "/versions");
            case "CREATE_DRAFT" -> post(BASE + "/versions/draft")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {
                              "policyType": "SELLER_TERMS",
                              "audience": "SELLER",
                              "language": "vi",
                              "title": "Seller Terms",
                              "version": "1.0.0",
                              "contentMarkdown": "# Seller Terms"
                            }
                            """);
            case "PUBLISH" -> request(HttpMethod.POST, BASE + "/versions/" + VERSION_ID + "/publish")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reason\":\"Release\"}");
            case "STATS" -> get(BASE + "/versions/" + VERSION_ID + "/consent-stats");
            case "AUDITS" -> get(BASE + "/audits");
            default -> throw new IllegalArgumentException(action);
        };
    }

    private MockHttpServletRequestBuilder asAuthorizedAdmin(MockHttpServletRequestBuilder builder) {
        return builder.with(user("admin").authorities(
                new SimpleGrantedAuthority("ROLE_ADMIN"),
                new SimpleGrantedAuthority("ADMIN_CONFIG_MANAGE")
        ));
    }
}

package com.secondlife.secondlife.security;

import com.secondlife.secondlife.common.PageResponse;
import com.secondlife.secondlife.config.SecurityConfig;
import com.secondlife.secondlife.controller.OrderReviewController;
import com.secondlife.secondlife.dto.response.OrderReviewResponse;
import com.secondlife.secondlife.dto.response.SellerReviewSummaryResponse;
import com.secondlife.secondlife.exception.GlobalExceptionHandler;
import com.secondlife.secondlife.security.authentication.AccessTokenAuthenticator;
import com.secondlife.secondlife.security.filter.InspectionSealRateLimitingFilter;
import com.secondlife.secondlife.security.handler.RestAccessDeniedHandler;
import com.secondlife.secondlife.security.handler.RestAuthenticationEntryPoint;
import com.secondlife.secondlife.security.jwt.JwtAuthenticationFilter;
import com.secondlife.secondlife.service.OrderReviewService;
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
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PublicReviewAuthorizationTest {
    private static final UUID SELLER_ID = UUID.randomUUID();
    private static final UUID POST_ID = UUID.randomUUID();
    private static final UUID ORDER_ID = UUID.randomUUID();

    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private OrderReviewService orderReviewService;

    @Configuration
    @EnableWebMvc
    @EnableMethodSecurity
    @Import(SecurityConfig.class)
    static class Config implements WebMvcConfigurer {
        @Override
        public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
            resolvers.add(new PageableHandlerMethodArgumentResolver());
        }

        @Bean OrderReviewService orderReviewService() { return mock(OrderReviewService.class); }
        @Bean CurrentUserProvider currentUserProvider() { return mock(CurrentUserProvider.class); }
        @Bean OrderReviewController orderReviewController(OrderReviewService s, CurrentUserProvider p) {
            return new OrderReviewController(s, p);
        }
        @Bean JwtAuthenticationFilter jwt() { return new JwtAuthenticationFilter(mock(AccessTokenAuthenticator.class)); }
        @Bean InspectionSealRateLimitingFilter seals() { return new InspectionSealRateLimitingFilter(); }
        @Bean RestAuthenticationEntryPoint unauthorized() { return new RestAuthenticationEntryPoint(new ObjectMapper()); }
        @Bean RestAccessDeniedHandler forbidden() { return new RestAccessDeniedHandler(new ObjectMapper()); }
        @Bean GlobalExceptionHandler errors() { return new GlobalExceptionHandler(); }
        @Bean UserDetailsService users() { return mock(UserDetailsService.class); }
    }

    @BeforeAll
    void setup() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test-cors", Map.of(
                "app.cors.allowed-origins", "http://localhost:3000",
                "app.cors.allowed-methods", "GET,POST,PUT,DELETE,OPTIONS",
                "app.cors.allowed-headers", "*",
                "app.cors.allow-credentials", "true",
                "app.cors.max-age-seconds", "3600")));
        context.register(Config.class);
        context.refresh();
        orderReviewService = context.getBean(OrderReviewService.class);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterAll
    void close() { context.close(); }

    @BeforeEach
    void resetService() {
        reset(orderReviewService);
        when(orderReviewService.getSellerSummary(SELLER_ID)).thenReturn(
                new SellerReviewSummaryResponse(SELLER_ID, 4.8, 10, Map.of(5, 8L, 4, 2L)));
        PageResponse<OrderReviewResponse> emptyPage = new PageResponse<>(List.of(), 0, 10, 0, 0, true);
        when(orderReviewService.getSellerReviews(eq(SELLER_ID), any(Pageable.class))).thenReturn(emptyPage);
        when(orderReviewService.getPostReviews(eq(POST_ID), any(Pageable.class))).thenReturn(emptyPage);
    }

    @ParameterizedTest
    @ValueSource(strings = {"seller-summary", "seller-reviews", "post-reviews"})
    void anonymousUsersCanReadPublicReviews(String endpoint) throws Exception {
        String path = switch (endpoint) {
            case "seller-summary" -> "/api/v1/sellers/" + SELLER_ID + "/reviews/summary";
            case "seller-reviews" -> "/api/v1/sellers/" + SELLER_ID + "/reviews";
            case "post-reviews" -> "/api/v1/posts/" + POST_ID + "/reviews";
            default -> throw new IllegalArgumentException(endpoint);
        };
        mvc.perform(get(path)).andExpect(status().isOk());
    }

    @Test
    void anonymousUsersCannotAccessOrderReviewEndpoints() throws Exception {
        mvc.perform(get("/api/v1/orders/" + ORDER_ID + "/review")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/orders/" + ORDER_ID + "/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5,\"comment\":\"Great\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(orderReviewService);
    }

    @Test
    void sellerReviewSummaryDelegatesCorrectSellerId() throws Exception {
        mvc.perform(get("/api/v1/sellers/" + SELLER_ID + "/reviews/summary"))
                .andExpect(status().isOk());
        verify(orderReviewService).getSellerSummary(SELLER_ID);
    }
}

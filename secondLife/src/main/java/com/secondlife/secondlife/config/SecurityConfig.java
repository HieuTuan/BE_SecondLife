package com.secondlife.secondlife.config;

import com.secondlife.secondlife.security.handler.RestAccessDeniedHandler;
import com.secondlife.secondlife.security.handler.RestAuthenticationEntryPoint;
import com.secondlife.secondlife.security.jwt.JwtAuthenticationFilter;
import com.secondlife.secondlife.security.filter.InspectionSealRateLimitingFilter;
import com.secondlife.secondlife.security.filter.PolicyConsentEnforcementFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(CorsProperties.class)
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final InspectionSealRateLimitingFilter sealRateLimitingFilter;
    private final ObjectProvider<PolicyConsentEnforcementFilter> policyConsentEnforcementFilterProvider;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final CorsProperties corsProperties;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .authorizeHttpRequests(auth -> auth
                        // Swagger UI & OpenAPI docs endpoints
                        .requestMatchers(
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs/**",
                                "/swagger-resources/**",
                                "/webjars/**"
                        ).permitAll()
                        .requestMatchers("/api/auth/change-password").authenticated()
                        // Public auth endpoints
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers("/api/v1/health", "/health").permitAll()
                        .requestMatchers("/ws/**").permitAll()
                        .requestMatchers("/api/v1/webhooks/sepay").permitAll()
                        .requestMatchers(HttpMethod.POST,"/api/v1/shipping/lalamove/callback").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/policies/current",
                                "/api/v1/policies/versions",
                                "/api/v1/policies/versions/*",
                                "/api/v1/posts",
                                "/api/v1/posts/*",
                                "/api/v1/posts/*/reviews",
                                "/api/v1/sellers/*/reputation",
                                "/api/v1/sellers/*/reviews",
                                "/api/v1/sellers/*/reviews/summary",
                                "/api/v1/categories",
                                "/api/v1/categories/**",
                                "/api/v1/items",
                                "/api/v1/items/**"
                        ).permitAll()
                        .requestMatchers("/api/v1/inspection/quote").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/inspection/seal/*", "/api/v1/inspections/seal/*").permitAll()
                        .requestMatchers("/api/v1/wallets/withdrawals/mobile-upload/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        // Administrative role assignment is also guarded at the filter boundary.
                        .requestMatchers("/api/v1/admin/permissions", "/api/v1/admin/permissions/**",
                                "/api/v1/admin/roles", "/api/v1/admin/roles/**",
                                "/api/v1/admin/users/*/roles", "/api/v1/admin/users/*/role-changes")
                        .access(AuthorizationManagers.allOf(
                                AuthorityAuthorizationManager.hasRole("ADMIN"),
                                AuthorityAuthorizationManager.hasAuthority("ADMIN_RBAC_MANAGE")))
                        .requestMatchers("/api/v1/admin/policies", "/api/v1/admin/policies/**")
                        .access(AuthorizationManagers.allOf(
                                AuthorityAuthorizationManager.hasRole("ADMIN"),
                                AuthorityAuthorizationManager.hasAuthority("ADMIN_CONFIG_MANAGE")))
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(sealRateLimitingFilter, JwtAuthenticationFilter.class);

        PolicyConsentEnforcementFilter policyFilter = policyConsentEnforcementFilterProvider.getIfAvailable();
        if (policyFilter != null) {
            http.addFilterAfter(policyFilter, JwtAuthenticationFilter.class);
        }

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.stream(corsProperties.allowedOrigins().split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();

        configuration.setAllowedOriginPatterns(origins);
        configuration.setAllowedMethods(Arrays.stream(corsProperties.allowedMethods().split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).toList());
        List<String> rawHeaders = Arrays.stream(corsProperties.allowedHeaders().split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).toList();
        List<String> effectiveHeaders = new java.util.ArrayList<>(rawHeaders);
        if (!effectiveHeaders.contains("*")) {
            effectiveHeaders.add("*");
        }
        if (!effectiveHeaders.contains("ngrok-skip-browser-warning")) {
            effectiveHeaders.add("ngrok-skip-browser-warning");
        }
        configuration.setAllowedHeaders(effectiveHeaders);
        configuration.setExposedHeaders(List.of("Content-Disposition"));
        configuration.setAllowCredentials(corsProperties.allowCredentials());
        configuration.setMaxAge(corsProperties.maxAgeSeconds());

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }
}

package com.memap.apigateway.config.security;

import jakarta.servlet.http.Cookie;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.RegexRequestMatcher;
import org.springframework.http.HttpMethod;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public FilterRegistrationBean<ActiveUserStatusFilter> disableServletRegistration(ActiveUserStatusFilter filter) {
        FilterRegistrationBean<ActiveUserStatusFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    private static final String[] SWAGGER_ENDPOINTS = {
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/v3/api-docs",
            "/v3/api-docs/**",
            "/profile/api-docs",
            "/profile/api-docs/**",
            "/profile/v3/api-docs",
            "/profile/v3/api-docs/**",
            "/roadmap/api-docs",
            "/roadmap/api-docs/**",
            "/roadmap/v3/api-docs",
            "/roadmap/v3/api-docs/**",
            "/notification/v3/api-docs",
            "/notification/v3/api-docs/**",
            "/storage/api-docs",
            "/storage/api-docs/**",
            "/storage/v3/api-docs",
            "/storage/v3/api-docs/**",
            "/ai/api-docs",
            "/ai/api-docs/**",
            "/ai/v3/api-docs",
            "/ai/v3/api-docs/**",
            "/payment/api-docs",
            "/payment/api-docs/**",
            "/payment/v3/api-docs",
            "/payment/v3/api-docs/**"
    };

    private static final String[] PUBLIC_ENDPOINTS = {
            "/actuator/**",
            "/profile/authentication/login",
            "/profile/authentication/refresh-token",
            "/profile/users/register",
            "/profile/users/forgot-password",
            "/profile/invitations/accept",
            "/profile/invitations/validate"
    };

    /**
     * Higher-priority filter chain for Swagger/API docs endpoints.
     * Bypasses OAuth2 resource server processing entirely so these
     * endpoints are always accessible without authentication.
     */
    @Bean
    @Order(0)
    public SecurityFilterChain swaggerFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatchers(matchers -> matchers.requestMatchers(SWAGGER_ENDPOINTS))
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }

    @Bean
    @Order(1)
    public SecurityFilterChain filterChain(HttpSecurity http, ActiveUserStatusFilter activeUserStatusFilter) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .authorizeHttpRequests(auth -> auth
                        // Service-to-service snapshots must never be exposed by the public route.
                        .requestMatchers("/roadmap/internal/embedding-sources", "/roadmap/internal/embedding-sources/**").denyAll()
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers(RegexRequestMatcher.regexMatcher("^/payment/api/v1/internal/.*$")).denyAll()
                        .requestMatchers(RegexRequestMatcher.regexMatcher(HttpMethod.GET,
                                "^/payment/api/v1/(?:subscriptions/plans|credits/packages)$")).permitAll()
                        .requestMatchers(RegexRequestMatcher.regexMatcher("^/payment/webhooks/(?:payos|stripe)$")).permitAll()
                        // Let roadmap-service make the per-roadmap PUBLIC/private decision.
                        .requestMatchers(HttpMethod.GET, "/roadmap/api/roadmap/*/published").permitAll()
                        .requestMatchers(RegexRequestMatcher.regexMatcher(HttpMethod.GET,
                                "^/storage/file/(?:[0-9a-fA-F]{24}|[0-9a-fA-F-]{36})(/(?:access|download))?$" )).permitAll()
                        // Community is readable by guests; only GET is allowed, writes still need a token.
                        .requestMatchers(HttpMethod.GET, "/roadmap/learning/api/v1/community/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .bearerTokenResolver(cookieBearerTokenResolver())
                        .jwt(Customizer.withDefaults()));

        http.addFilterAfter(activeUserStatusFilter, BearerTokenAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public BearerTokenResolver cookieBearerTokenResolver() {
        return request -> {
            // 1. Check Authorization Header first (Gateway Token Relay)
            String authorization = request.getHeader("Authorization");
            if (authorization != null && authorization.startsWith("Bearer ")) {
                return authorization.substring(7);
            }

            // 2. Check query parameter (for SSE EventSource connections)
            String tokenParam = request.getParameter("token");
            if (tokenParam != null && !tokenParam.isEmpty()) {
                return tokenParam;
            }

            // 3. Fallback to Cookie (Direct access/Legacy)
            if (request.getCookies() != null) {
                for (Cookie cookie : request.getCookies()) {
                    if ("access_token".equals(cookie.getName())) {
                        return cookie.getValue();
                    }
                }
            }
            return null;
        };
    }

    // Cấu hình CORS chính cho toàn hệ thống
    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        // Use allowedOriginPatterns instead of allowedOrigins when allowCredentials is
        // true
        configuration.setAllowedOriginPatterns(Arrays.asList(
                "http://127.0.0.1:5500",
                "http://127.0.0.1:5173",
                "http://localhost:4000",
                "http://localhost:5173",
                "http://localhost:3000",
                "http://localhost:8082",
                "http://localhost:8090",
                "https://prememapp.vercel.app",
                "https://memapp.vercel.app",
                "https://admin.memap.id.vn",
                "https://roadmap.memap.id.vn",
                "https://api.memap.id.vn"));
        configuration.setAllowCredentials(true);
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(Arrays.asList("Authorization", "Content-Disposition"));
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}

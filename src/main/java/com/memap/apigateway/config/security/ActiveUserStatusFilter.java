package com.memap.apigateway.config.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Authoritative account-state check for every authenticated HTTP request. */
@Component
public class ActiveUserStatusFilter extends OncePerRequestFilter {
    private final RestClient profileClient;
    private final String internalApiKey;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    public ActiveUserStatusFilter(
            @Value("${PROFILE_SERVICE_URI:http://localhost:8082}") String profileServiceUri,
            @Value("${INTERNAL_API_KEY:}") String internalApiKey) {
        this(createProfileClient(profileServiceUri), internalApiKey);
    }

    private static RestClient createProfileClient(String profileServiceUri) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(750);
        requestFactory.setReadTimeout(1000);
        return RestClient.builder().baseUrl(profileServiceUri).requestFactory(requestFactory).build();
    }

    ActiveUserStatusFilter(RestClient profileClient, String internalApiKey) {
        this.profileClient = profileClient;
        this.internalApiKey = internalApiKey;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/actuator/") || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs") || path.startsWith("/profile/api-docs")
                || path.startsWith("/profile/v3/api-docs")
                || path.equals("/profile/authentication/login")
                || path.equals("/profile/authentication/refresh-token")
                || path.equals("/profile/users/register")
                || path.equals("/profile/users/forgot-password")
                || path.equals("/profile/invitations/accept")
                || path.equals("/profile/invitations/validate")
                || path.equals("/payment/webhooks/payos")
                || (HttpMethod.GET.matches(request.getMethod())
                && (path.matches("^/roadmap/api/roadmap/[^/]+/published$")
                || path.matches("^/payment/api/v1/(subscriptions/plans|credits/packages)$")
                || path.matches("^/storage/file/(?:[0-9a-fA-F]{24}|[0-9a-fA-F-]{36})(/(?:access|download))?$")));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            chain.doFilter(request, response);
            return;
        }
        String subject = jwtAuthentication.getToken().getSubject();
        if (subject == null || subject.isBlank() || internalApiKey.isBlank()) {
            response.sendError(HttpStatus.FORBIDDEN.value(), "Account status could not be verified");
            return;
        }
        String status;
        try {
            String body = profileClient.get()
                    .uri("/profile/internal/users/{userId}/status", subject)
                    .header("X-Internal-Api-Key", internalApiKey)
                    .retrieve().body(String.class);
            JsonNode payload = body == null ? null : objectMapper.readTree(body);
            status = payload == null || payload.get("result") == null
                    ? null : payload.get("result").asText();
        } catch (HttpClientErrorException rejectedByProfile) {
            response.sendError(HttpStatus.FORBIDDEN.value(), "Account is not active");
            return;
        } catch (Exception unavailable) {
            response.sendError(HttpStatus.SERVICE_UNAVAILABLE.value(), "Account status could not be verified");
            return;
        }
        boolean bootstrap = "UNKNOWN".equals(status)
                && "/profile/users/my-profile".equals(request.getRequestURI());
        if (!"ACTIVE".equals(status) && !bootstrap) {
            response.sendError(HttpStatus.FORBIDDEN.value(), "Account is not active");
            return;
        }
        chain.doFilter(request, response);
    }
}

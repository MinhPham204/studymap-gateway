package com.memap.apigateway.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collection;
import java.util.Set;

/**
 * Filter that removes duplicate CORS headers from downstream service responses.
 * When the API Gateway proxies requests to downstream services that also have
 * their own CORS configuration, the browser may receive duplicate CORS headers
 * (e.g. two Access-Control-Allow-Origin headers), which causes the browser
 * to reject the response.
 *
 * This filter wraps the response to strip any CORS headers set by downstream
 * services, allowing only the gateway's CORS headers (set by Spring Security)
 * to be used.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorsDeduplicationFilter extends OncePerRequestFilter {

  private static final Set<String> CORS_HEADERS = Set.of(
      HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN.toLowerCase(),
      HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS.toLowerCase(),
      HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS.toLowerCase(),
      HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS.toLowerCase(),
      HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS.toLowerCase(),
      HttpHeaders.ACCESS_CONTROL_MAX_AGE.toLowerCase(),
      HttpHeaders.VARY.toLowerCase());

  @Override
  protected void doFilterInternal(HttpServletRequest request,
      HttpServletResponse response,
      FilterChain filterChain)
      throws ServletException, IOException {

    CorsHeaderDeduplicatingResponse wrappedResponse = new CorsHeaderDeduplicatingResponse(response);
    filterChain.doFilter(request, wrappedResponse);
  }

  /**
   * Response wrapper that prevents duplicate CORS headers.
   * It tracks which CORS headers have already been set and skips duplicates.
   */
  private static class CorsHeaderDeduplicatingResponse extends HttpServletResponseWrapper {

    public CorsHeaderDeduplicatingResponse(HttpServletResponse response) {
      super(response);
    }

    @Override
    public void addHeader(String name, String value) {
      if (isCorsHeader(name) && containsHeader(name)) {
        // Skip adding duplicate CORS header
        return;
      }
      super.addHeader(name, value);
    }

    @Override
    public void setHeader(String name, String value) {
      // Allow setHeader to always override (this is how Spring Security sets CORS
      // headers)
      super.setHeader(name, value);
    }

    private boolean isCorsHeader(String name) {
      return name != null && CORS_HEADERS.contains(name.toLowerCase());
    }
  }
}

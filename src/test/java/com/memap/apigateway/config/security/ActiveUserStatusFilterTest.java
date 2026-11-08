package com.memap.apigateway.config.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import jakarta.servlet.FilterChain;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ActiveUserStatusFilterTest {
    private static final String STATUS_URL = "http://profile/profile/internal/users/user-123/status";

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private TestFixture fixture(String key) {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://profile");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        return new TestFixture(new ActiveUserStatusFilter(builder.build(), key), server);
    }

    private MockHttpServletRequest authenticatedRequest(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setRequestURI(path);
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject("user-123").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        return request;
    }

    @Test
    void activeSubjectContinuesToDownstream() throws Exception {
        TestFixture fixture = fixture("shared-key");
        fixture.server.expect(requestTo(STATUS_URL))
                .andRespond(withSuccess("{\"result\":\"ACTIVE\"}", MediaType.APPLICATION_JSON));
        FilterChain chain = mock(FilterChain.class);

        fixture.filter.doFilter(authenticatedRequest("/profile/roadmap/private"), new MockHttpServletResponse(), chain);

        verify(chain).doFilter(any(), any());
        fixture.server.verify();
    }

    @Test
    void removedSubjectIsDeniedBeforeDownstream() throws Exception {
        TestFixture fixture = fixture("shared-key");
        fixture.server.expect(requestTo(STATUS_URL))
                .andRespond(withSuccess("{\"result\":\"REMOVED\"}", MediaType.APPLICATION_JSON));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        fixture.filter.doFilter(authenticatedRequest("/profile/roadmap/private"), response, chain);

        assertEquals(HttpStatus.FORBIDDEN.value(), response.getStatus());
        verifyNoInteractions(chain);
        fixture.server.verify();
    }

    @Test
    void bannedSubjectIsDeniedBeforeDownstream() throws Exception {
        TestFixture fixture = fixture("shared-key");
        fixture.server.expect(requestTo(STATUS_URL))
                .andRespond(withSuccess("{\"result\":\"BANED\"}", MediaType.APPLICATION_JSON));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        fixture.filter.doFilter(authenticatedRequest("/profile/roadmap/private"), response, chain);

        assertEquals(HttpStatus.FORBIDDEN.value(), response.getStatus());
        verifyNoInteractions(chain);
        fixture.server.verify();
    }

    @Test
    void unknownSubjectIsDeniedExceptForTheAuthenticatedProfileBootstrapRoute() throws Exception {
        TestFixture denied = fixture("shared-key");
        denied.server.expect(requestTo(STATUS_URL))
                .andRespond(withSuccess("{\"result\":\"UNKNOWN\"}", MediaType.APPLICATION_JSON));
        MockHttpServletResponse deniedResponse = new MockHttpServletResponse();
        FilterChain deniedChain = mock(FilterChain.class);
        denied.filter.doFilter(authenticatedRequest("/profile/roadmap/private"), deniedResponse, deniedChain);
        assertEquals(HttpStatus.FORBIDDEN.value(), deniedResponse.getStatus());
        verifyNoInteractions(deniedChain);
        denied.server.verify();

        SecurityContextHolder.clearContext();
        TestFixture bootstrap = fixture("shared-key");
        bootstrap.server.expect(requestTo(STATUS_URL))
                .andRespond(withSuccess("{\"result\":\"UNKNOWN\"}", MediaType.APPLICATION_JSON));
        FilterChain bootstrapChain = mock(FilterChain.class);
        bootstrap.filter.doFilter(authenticatedRequest("/profile/users/my-profile"), new MockHttpServletResponse(), bootstrapChain);
        verify(bootstrapChain).doFilter(any(), any());
        bootstrap.server.verify();
    }

    @Test
    void profileFailureFailsClosedAndPublicBootstrapRoutesBypassTheLookup() throws Exception {
        TestFixture unavailable = fixture("shared-key");
        unavailable.server.expect(requestTo(STATUS_URL))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        MockHttpServletResponse unavailableResponse = new MockHttpServletResponse();
        FilterChain unavailableChain = mock(FilterChain.class);
        unavailable.filter.doFilter(authenticatedRequest("/profile/roadmap/private"), unavailableResponse, unavailableChain);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), unavailableResponse.getStatus());
        verifyNoInteractions(unavailableChain);
        unavailable.server.verify();

        SecurityContextHolder.clearContext();
        TestFixture publicRoute = fixture("shared-key");
        FilterChain publicChain = mock(FilterChain.class);
        publicRoute.filter.doFilter(new MockHttpServletRequest("GET", "/profile/invitations/validate"),
                new MockHttpServletResponse(), publicChain);
        verify(publicChain).doFilter(any(), any());
        publicRoute.server.verify();
    }

    private record TestFixture(ActiveUserStatusFilter filter, MockRestServiceServer server) { }
}

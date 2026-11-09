package com.memap.apigateway;

import com.memap.apigateway.config.security.ActiveUserStatusFilter;
import com.memap.apigateway.config.security.SecurityConfig;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitConfig(EmbeddingSourceGatewaySecurityTest.TestConfig.class)
@WebAppConfiguration
class EmbeddingSourceGatewaySecurityTest {
    @Configuration @EnableWebMvc @Import(SecurityConfig.class)
    static class TestConfig {
        @Bean JwtDecoder jwtDecoder() { return mock(JwtDecoder.class); }
        @Bean ActiveUserStatusFilter activeUserStatusFilter() {
            return new ActiveUserStatusFilter("http://localhost:1", "") {
                @Override protected boolean shouldNotFilter(HttpServletRequest request) { return true; }
            };
        }
        @Bean TestController testController() { return new TestController(); }
    }
    @RestController static class TestController {
        @GetMapping("/roadmap/internal/embedding-sources/{id}") String internal() { return "unexpected"; }
        @GetMapping("/roadmap/example") String ordinary() { return "ok"; }
    }
    @Autowired WebApplicationContext context;
    MockMvc mvc;
    @BeforeEach void setup() { mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build(); }
    @Test void deniesAuthenticatedRequestsToInternalSnapshot() throws Exception {
        mvc.perform(get("/roadmap/internal/embedding-sources/123").with(jwt())).andExpect(status().isForbidden());
        mvc.perform(get("/roadmap/example").with(jwt())).andExpect(status().isOk());
    }
}

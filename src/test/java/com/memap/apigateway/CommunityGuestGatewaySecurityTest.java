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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Community is the only area readable by guests, and only through GET. */
@SpringJUnitConfig(CommunityGuestGatewaySecurityTest.TestConfig.class)
@WebAppConfiguration
class CommunityGuestGatewaySecurityTest {
    private static final String COMMUNITY = "/roadmap/learning/api/v1/community";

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
        @GetMapping(COMMUNITY + "/posts") String feed() { return "ok"; }
        @GetMapping(COMMUNITY + "/posts/{id}") String post() { return "ok"; }
        @GetMapping(COMMUNITY + "/topics") String topics() { return "ok"; }
        @PostMapping(COMMUNITY + "/topics/{id}/posts") String create() { return "ok"; }
        @PutMapping(COMMUNITY + "/posts/{id}") String edit() { return "ok"; }
        @DeleteMapping(COMMUNITY + "/posts/{id}") String remove() { return "ok"; }
        @GetMapping("/roadmap/learning/api/v1/my-learning/items") String myLearning() { return "private"; }
        @GetMapping("/roadmap/learning/api/v1/communityx") String lookalike() { return "private"; }
        @GetMapping("/roadmap/example") String ordinary() { return "private"; }
    }

    @Autowired WebApplicationContext context;
    MockMvc mvc;

    @BeforeEach void setup() { mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build(); }

    @Test void guestsCanReadCommunity() throws Exception {
        mvc.perform(get(COMMUNITY + "/posts")).andExpect(status().isOk());
        mvc.perform(get(COMMUNITY + "/posts/p1")).andExpect(status().isOk());
        mvc.perform(get(COMMUNITY + "/topics")).andExpect(status().isOk());
    }

    @Test void guestsCannotWriteCommunity() throws Exception {
        mvc.perform(post(COMMUNITY + "/topics/t1/posts").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(COMMUNITY + "/posts/p1").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete(COMMUNITY + "/posts/p1")).andExpect(status().isUnauthorized());
    }

    @Test void otherPathsStillNeedAToken() throws Exception {
        mvc.perform(get("/roadmap/learning/api/v1/my-learning/items")).andExpect(status().isUnauthorized());
        mvc.perform(get("/roadmap/learning/api/v1/communityx")).andExpect(status().isUnauthorized());
        mvc.perform(get("/roadmap/example")).andExpect(status().isUnauthorized());
    }

    @Test void signedInUsersKeepWorkingEverywhere() throws Exception {
        mvc.perform(get(COMMUNITY + "/posts").with(jwt())).andExpect(status().isOk());
        mvc.perform(post(COMMUNITY + "/topics/t1/posts").with(jwt()).contentType("application/json").content("{}"))
                .andExpect(status().isOk());
        mvc.perform(get("/roadmap/example").with(jwt())).andExpect(status().isOk());
    }
}

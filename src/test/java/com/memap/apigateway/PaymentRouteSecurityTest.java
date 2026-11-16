package com.memap.apigateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.TestPropertySource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "PAYMENT_SERVICE_URI=http://127.0.0.1:1")
class PaymentRouteSecurityTest {
    @Autowired MockMvc mockMvc;

    @Test
    void publicCatalogsAndPayOsWebhookPassAuthenticationAndReachTheConfiguredRoute() {
        assertThatThrownBy(() -> mockMvc.perform(get("/payment/api/v1/subscriptions/plans")))
                .hasMessageContaining("I/O error");
        assertThatThrownBy(() -> mockMvc.perform(get("/payment/api/v1/credits/packages")))
                .hasMessageContaining("I/O error");
        assertThatThrownBy(() -> mockMvc.perform(get("/payment/webhooks/payos")))
                .hasMessageContaining("I/O error");
    }

    @Test
    void stripeWebhookPassesAuthenticationAndReachesTheConfiguredRoute() {
        // Webhook the dung chu ky Stripe, khong co JWT; thieu whitelist thi Gateway tra 401 va khong bao gio xac nhan thanh toan.
        assertThatThrownBy(() -> mockMvc.perform(post("/payment/webhooks/stripe")))
                .hasMessageContaining("I/O error");
    }

    @Test
    void onlyTheTwoProviderWebhooksAreOpen() throws Exception {
        mockMvc.perform(post("/payment/webhooks/other")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/payment/webhooks/stripe/extra")).andExpect(status().isUnauthorized());
    }

    @Test
    void internalRoutesAreDeniedAndCustomerPaymentRoutesRemainAuthenticated() throws Exception {
        mockMvc.perform(get("/payment/api/v1/internal/credits/consume").with(jwt()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/payment/api/v1/internal/subscriptions/plan-limits-for-user").with(jwt()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/payment/api/v1/payments/history"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/payment/api/v1/payment-orders/order-1"))
                .andExpect(status().isUnauthorized());
    }
}

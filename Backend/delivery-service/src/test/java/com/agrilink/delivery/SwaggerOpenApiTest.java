package com.agrilink.delivery;

import com.agrilink.delivery.repository.DeliveryRepository;
import com.agrilink.delivery.repository.TrackingEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration",
        "spring.rabbitmq.listener.simple.auto-startup=false"
})
@AutoConfigureMockMvc
class SwaggerOpenApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DeliveryRepository deliveryRepository;

    @MockBean
    private TrackingEventRepository trackingEventRepository;

    @MockBean
    private JwtDecoder jwtDecoder;

    @Test
    void openApiDocsShouldReturn200WithDeliveryEndpoints() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("bearerAuth")))
                .andExpect(content().string(containsString("/api/ms4/deliveries")))
                .andExpect(content().string(containsString("/api/ms4/deliveries/{id}/assign")))
                .andExpect(content().string(containsString("/api/ms4/deliveries/{id}/status")))
                .andExpect(content().string(containsString("/api/ms4/deliveries/{id}/confirm-reception")))
                .andExpect(content().string(containsString("/api/ms4/deliveries/{id}/tracking")))
                .andExpect(content().string(containsString("/api/ms4/deliveries/client/{clientId}")))
                .andExpect(content().string(containsString("/api/ms4/deliveries/transporter/{transporterId}")))
                .andExpect(content().string(containsString("/api/ms4/deliveries/transporter/{transporterId}/active-count")))
                .andExpect(content().string(not(containsString("http://localhost:9000"))));
    }

    @Test
    void swaggerUiShouldReturn200() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Swagger UI")));
    }

    @Test
    void actuatorHealthAndInfoShouldBeAccessibleWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isOk());

        int healthStatus = mockMvc.perform(get("/actuator/health"))
                .andReturn()
                .getResponse()
                .getStatus();
        assertThat(healthStatus).isNotIn(401, 403);
    }

    @Test
    void businessEndpointShouldRequireAuthenticationInFullContext() throws Exception {
        mockMvc.perform(get("/api/ms4/deliveries/76b1d0e3-ad40-46e3-b3b9-c78d40a4e155"))
                .andExpect(status().isUnauthorized());
    }
}

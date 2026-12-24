package com.agrilink.delivery.controller;

import com.agrilink.delivery.dto.response.DeliveryResponse;
import com.agrilink.delivery.enums.DeliveryStatus;
import com.agrilink.delivery.exception.GlobalExceptionHandler;
import com.agrilink.delivery.security.DeliverySecurityService;
import com.agrilink.delivery.security.JwtAuthConverter;
import com.agrilink.delivery.security.SecurityConfig;
import com.agrilink.delivery.service.DeliveryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DeliveryController.class)
@Import({
        GlobalExceptionHandler.class,
        SecurityConfig.class,
        JwtAuthConverter.class,
        DeliverySecurityService.class
})
class DeliveryListingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtAuthConverter jwtAuthConverter;

    @MockBean
    private DeliveryService deliveryService;

    @MockBean
    private JwtDecoder jwtDecoder;

    private final UUID adminId = UUID.randomUUID();
    private final UUID clientId = UUID.randomUUID();
    private final UUID otherClientId = UUID.randomUUID();
    private final UUID transporterId = UUID.randomUUID();
    private final UUID otherTransporterId = UUID.randomUUID();

    private JwtAuthenticationToken jwtAuth(String subject, String... roles) {
        Jwt jwt = Jwt.withTokenValue("mock-token")
                .header("alg", "RS256")
                .subject(subject)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .build();
        return (JwtAuthenticationToken) jwtAuthConverter.build().convert(jwt);
    }

    private DeliveryResponse sampleDelivery(UUID cId, UUID tId, DeliveryStatus status) {
        return DeliveryResponse.builder()
                .id(UUID.randomUUID())
                .orderId(UUID.randomUUID())
                .clientId(cId)
                .transporterId(tId)
                .deliveryAddress("Avenue Habib Bourguiba, Tunis")
                .expectedDeliveryDate(LocalDateTime.now().plusDays(2))
                .status(status)
                .build();
    }

    @Test
    void admin_shouldListAllClientAndTransporterDeliveries() throws Exception {
        DeliveryResponse d1 = sampleDelivery(clientId, transporterId, DeliveryStatus.ASSIGNED);
        DeliveryResponse d2 = sampleDelivery(otherClientId, null, DeliveryStatus.PENDING);

        when(deliveryService.getAllDeliveries()).thenReturn(List.of(d1, d2));
        when(deliveryService.getDeliveriesByClientId(clientId)).thenReturn(List.of(d1));
        when(deliveryService.getDeliveriesByTransporterId(transporterId)).thenReturn(List.of(d1));

        mockMvc.perform(get("/api/ms4/deliveries")
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(d1.getId().toString()))
                .andExpect(jsonPath("$[1].id").value(d2.getId().toString()));

        mockMvc.perform(get("/api/ms4/deliveries/client/{clientId}", clientId)
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].clientId").value(clientId.toString()));

        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}", transporterId)
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].transporterId").value(transporterId.toString()));
    }

    @Test
    void admin_shouldReturn200WithEmptyArrayWhenNoDeliveriesExist() throws Exception {
        when(deliveryService.getAllDeliveries()).thenReturn(List.of());
        when(deliveryService.getDeliveriesByClientId(clientId)).thenReturn(List.of());
        when(deliveryService.getDeliveriesByTransporterId(transporterId)).thenReturn(List.of());

        mockMvc.perform(get("/api/ms4/deliveries")
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        mockMvc.perform(get("/api/ms4/deliveries/client/{clientId}", clientId)
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}", transporterId)
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void client_shouldOnlyListOwnDeliveries() throws Exception {
        DeliveryResponse own = sampleDelivery(clientId, transporterId, DeliveryStatus.IN_TRANSIT);
        when(deliveryService.getDeliveriesByClientId(clientId)).thenReturn(List.of(own));

        mockMvc.perform(get("/api/ms4/deliveries/client/{clientId}", clientId)
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].clientId").value(clientId.toString()));

        // Forbidden: other client UUID
        mockMvc.perform(get("/api/ms4/deliveries/client/{clientId}", otherClientId)
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Forbidden: global admin listing
        mockMvc.perform(get("/api/ms4/deliveries")
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Forbidden: transporter listing
        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}", transporterId)
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Forbidden: non-UUID sub (e.g. numeric MS1 ID)
        mockMvc.perform(get("/api/ms4/deliveries/client/{clientId}", clientId)
                        .with(authentication(jwtAuth("42", "CLIENT"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verify(deliveryService, never()).getDeliveriesByClientId(otherClientId);
        verify(deliveryService, never()).getAllDeliveries();
        verify(deliveryService, never()).getDeliveriesByTransporterId(any());
    }

    @Test
    void transporter_shouldOnlyListOwnAssignedDeliveries() throws Exception {
        DeliveryResponse assigned = sampleDelivery(clientId, transporterId, DeliveryStatus.PICKED_UP);
        when(deliveryService.getDeliveriesByTransporterId(transporterId)).thenReturn(List.of(assigned));

        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}", transporterId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].transporterId").value(transporterId.toString()));

        // Forbidden: other transporter UUID
        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}", otherTransporterId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Forbidden: global admin listing
        mockMvc.perform(get("/api/ms4/deliveries")
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Forbidden: client listing
        mockMvc.perform(get("/api/ms4/deliveries/client/{clientId}", clientId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verify(deliveryService, never()).getDeliveriesByTransporterId(otherTransporterId);
        verify(deliveryService, never()).getAllDeliveries();
        verify(deliveryService, never()).getDeliveriesByClientId(any());
    }

    @Test
    void missingOrInvalidJwt_shouldReturn401OnAllListingEndpoints() throws Exception {
        mockMvc.perform(get("/api/ms4/deliveries"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/ms4/deliveries/client/{clientId}", clientId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}", transporterId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        when(jwtDecoder.decode("bad.jwt.token"))
                .thenThrow(new BadJwtException("Invalid token"));

        mockMvc.perform(get("/api/ms4/deliveries")
                        .header("Authorization", "Bearer bad.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void unsupportedRole_shouldReturn403OnAllListingEndpoints() throws Exception {
        UUID farmerId = UUID.randomUUID();

        mockMvc.perform(get("/api/ms4/deliveries")
                        .with(authentication(jwtAuth(farmerId.toString(), "AGRICULTEUR"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/ms4/deliveries/client/{clientId}", farmerId)
                        .with(authentication(jwtAuth(farmerId.toString(), "AGRICULTEUR"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}", farmerId)
                        .with(authentication(jwtAuth(farmerId.toString(), "AGRICULTEUR"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void invalidUuidAndActiveCountRouteCoexistence_shouldWorkCorrectly() throws Exception {
        mockMvc.perform(get("/api/ms4/deliveries/client/not-a-uuid")
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/ms4/deliveries/transporter/not-a-uuid")
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        when(deliveryService.countActiveDeliveriesByTransporter(transporterId)).thenReturn(3L);
        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}/active-count", transporterId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isOk())
                .andExpect(content().string("3"));

        verify(deliveryService, never()).getDeliveriesByTransporterId(transporterId);
    }
}

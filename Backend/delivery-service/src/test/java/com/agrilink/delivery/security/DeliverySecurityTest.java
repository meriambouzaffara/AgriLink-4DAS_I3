package com.agrilink.delivery.security;

import com.agrilink.delivery.controller.DeliveryController;
import com.agrilink.delivery.dto.request.AssignTransporterRequest;
import com.agrilink.delivery.dto.request.CreateDeliveryRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryInfoRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryStatusRequest;
import com.agrilink.delivery.dto.response.DeliveryResponse;
import com.agrilink.delivery.dto.response.TrackingEventResponse;
import com.agrilink.delivery.enums.DeliveryStatus;
import com.agrilink.delivery.exception.GlobalExceptionHandler;
import com.agrilink.delivery.service.DeliveryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.GrantedAuthority;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
class DeliverySecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtAuthConverter jwtAuthConverter;

    @MockBean
    private DeliveryService deliveryService;

    @MockBean
    private JwtDecoder jwtDecoder;

    private final UUID deliveryId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final UUID clientId = UUID.randomUUID();
    private final UUID otherClientId = UUID.randomUUID();
    private final UUID transporterId = UUID.randomUUID();
    private final UUID otherTransporterId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();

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

    private DeliveryResponse sampleDelivery(DeliveryStatus status, UUID assignedTransporter) {
        return DeliveryResponse.builder()
                .id(deliveryId)
                .orderId(orderId)
                .clientId(clientId)
                .transporterId(assignedTransporter)
                .deliveryAddress("15 Avenue Habib Bourguiba, Tunis")
                .expectedDeliveryDate(LocalDateTime.now().plusDays(2))
                .status(status)
                .build();
    }

    @Test
    void jwtAuthConverter_shouldMapRealmRolesWithRolePrefix() {
        Jwt jwt = Jwt.withTokenValue("t")
                .header("alg", "RS256")
                .subject(adminId.toString())
                .claim("realm_access", Map.of("roles", List.of("ADMIN", "client", "TRANSPORTEUR", "  ")))
                .build();

        var token = jwtAuthConverter.build().convert(jwt);
        assertThat(token).isNotNull();
        assertThat(token.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_CLIENT", "ROLE_TRANSPORTEUR");
    }

    @Test
    void missingJwt_shouldReturn401OnAllBusinessEndpoints() throws Exception {
        CreateDeliveryRequest createReq = CreateDeliveryRequest.builder()
                .orderId(orderId)
                .clientId(clientId)
                .deliveryAddress("Tunis")
                .expectedDeliveryDate(LocalDateTime.now().plusDays(2))
                .build();

        mockMvc.perform(post("/api/ms4/deliveries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/ms4/deliveries/{id}", deliveryId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/ms4/deliveries/order/{orderId}", orderId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/ms4/deliveries/{id}/tracking", deliveryId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/assign", deliveryId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignTransporterRequest(transporterId))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/status", deliveryId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateDeliveryStatusRequest(DeliveryStatus.PICKED_UP, null))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void activeCount_shouldAllowUnauthenticatedCallWhileRejectingInvalidJwtAndUnauthorizedRoles() throws Exception {
        when(deliveryService.countActiveDeliveriesByTransporter(transporterId)).thenReturn(3L);

        // Unauthenticated internal MS1 Feign call -> 200 OK
        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}/active-count", transporterId))
                .andExpect(status().isOk())
                .andExpect(content().string("3"));

        // Invalid Bearer token -> still 401
        when(jwtDecoder.decode("invalid.active.count.token"))
                .thenThrow(new BadJwtException("Invalid token signature"));
        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}/active-count", transporterId)
                        .header("Authorization", "Bearer invalid.active.count.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Authenticated CLIENT or other TRANSPORTEUR -> still 403
        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}/active-count", transporterId)
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}/active-count", transporterId)
                        .with(authentication(jwtAuth(otherTransporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void invalidJwt_shouldReturn401WithJsonError() throws Exception {
        when(jwtDecoder.decode("invalid.jwt.token"))
                .thenThrow(new BadJwtException("Invalid token signature"));

        mockMvc.perform(get("/api/ms4/deliveries/{id}", deliveryId)
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void admin_shouldAccessAuthorizedOperationsIncludingCancelled() throws Exception {
        DeliveryResponse pending = sampleDelivery(DeliveryStatus.PENDING, null);
        DeliveryResponse cancelled = sampleDelivery(DeliveryStatus.CANCELLED, null);

        when(deliveryService.getDeliveryById(deliveryId)).thenReturn(pending);
        when(deliveryService.getDeliveryTracking(deliveryId)).thenReturn(List.of(
                TrackingEventResponse.builder()
                        .id(UUID.randomUUID())
                        .status(DeliveryStatus.PENDING)
                        .eventDate(LocalDateTime.now())
                        .description("Créée")
                        .build()
        ));
        when(deliveryService.updateDeliveryStatus(eq(deliveryId), any(UpdateDeliveryStatusRequest.class), eq(adminId)))
                .thenReturn(cancelled);
        when(deliveryService.countActiveDeliveriesByTransporter(transporterId)).thenReturn(4L);

        mockMvc.perform(get("/api/ms4/deliveries/{id}", deliveryId)
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/ms4/deliveries/{id}/tracking", deliveryId)
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/status", deliveryId)
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateDeliveryStatusRequest(DeliveryStatus.CANCELLED, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}/active-count", transporterId)
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(content().string("4"));
    }

    @Test
    void client_shouldAccessOwnDeliveryAndTrackingOnly() throws Exception {
        DeliveryResponse delivery = sampleDelivery(DeliveryStatus.IN_TRANSIT, transporterId);
        when(deliveryService.getDeliveryById(deliveryId)).thenReturn(delivery);
        when(deliveryService.getDeliveryByOrderId(orderId)).thenReturn(delivery);
        when(deliveryService.getDeliveryTracking(deliveryId)).thenReturn(List.of());

        mockMvc.perform(get("/api/ms4/deliveries/{id}", deliveryId)
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/ms4/deliveries/order/{orderId}", orderId)
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/ms4/deliveries/{id}/tracking", deliveryId)
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT"))))
                .andExpect(status().isOk());
    }

    @Test
    void client_shouldBeForbiddenFromOtherClientsDeliveryAndTracking() throws Exception {
        DeliveryResponse delivery = sampleDelivery(DeliveryStatus.IN_TRANSIT, transporterId);
        when(deliveryService.getDeliveryById(deliveryId)).thenReturn(delivery);
        when(deliveryService.getDeliveryByOrderId(orderId)).thenReturn(delivery);

        mockMvc.perform(get("/api/ms4/deliveries/{id}", deliveryId)
                        .with(authentication(jwtAuth(otherClientId.toString(), "CLIENT"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/ms4/deliveries/order/{orderId}", orderId)
                        .with(authentication(jwtAuth(otherClientId.toString(), "CLIENT"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/ms4/deliveries/{id}/tracking", deliveryId)
                        .with(authentication(jwtAuth(otherClientId.toString(), "CLIENT"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verify(deliveryService, never()).getDeliveryTracking(deliveryId);
    }

    @Test
    void nonAdmin_shouldBeForbiddenFromCreateAssignAndClientFromStatusAndActiveCount() throws Exception {
        CreateDeliveryRequest createReq = CreateDeliveryRequest.builder()
                .orderId(orderId)
                .clientId(clientId)
                .deliveryAddress("Tunis")
                .expectedDeliveryDate(LocalDateTime.now().plusDays(2))
                .build();
        AssignTransporterRequest assignReq = new AssignTransporterRequest(transporterId);
        UpdateDeliveryStatusRequest statusReq = new UpdateDeliveryStatusRequest(DeliveryStatus.PICKED_UP, null);

        mockMvc.perform(post("/api/ms4/deliveries")
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/ms4/deliveries")
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/assign", deliveryId)
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(assignReq)))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/assign", deliveryId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(assignReq)))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/status", deliveryId)
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusReq)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}/active-count", transporterId)
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT"))))
                .andExpect(status().isForbidden());

        verify(deliveryService, never()).createDelivery(any());
        verify(deliveryService, never()).assignTransporter(any(), any(), any());
        verify(deliveryService, never()).updateDeliveryStatus(any(), any(), any());
        verify(deliveryService, never()).countActiveDeliveriesByTransporter(any());
    }

    @Test
    void transporter_shouldAccessOnlyAssignedDeliveryTrackingAndOwnActiveCount() throws Exception {
        DeliveryResponse assigned = sampleDelivery(DeliveryStatus.ASSIGNED, transporterId);
        when(deliveryService.getDeliveryById(deliveryId)).thenReturn(assigned);
        when(deliveryService.getDeliveryByOrderId(orderId)).thenReturn(assigned);
        when(deliveryService.getDeliveryTracking(deliveryId)).thenReturn(List.of());
        when(deliveryService.countActiveDeliveriesByTransporter(transporterId)).thenReturn(2L);

        // Authorized owner
        mockMvc.perform(get("/api/ms4/deliveries/{id}", deliveryId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/ms4/deliveries/order/{orderId}", orderId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/ms4/deliveries/{id}/tracking", deliveryId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}/active-count", transporterId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isOk())
                .andExpect(content().string("2"));

        // Different transporter forbidden
        mockMvc.perform(get("/api/ms4/deliveries/{id}", deliveryId)
                        .with(authentication(jwtAuth(otherTransporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/ms4/deliveries/{id}/tracking", deliveryId)
                        .with(authentication(jwtAuth(otherTransporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}/active-count", transporterId)
                        .with(authentication(jwtAuth(otherTransporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/status", deliveryId)
                        .with(authentication(jwtAuth(otherTransporterId.toString(), "TRANSPORTEUR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateDeliveryStatusRequest(DeliveryStatus.PICKED_UP, null))))
                .andExpect(status().isForbidden());

        verify(deliveryService, never()).updateDeliveryStatus(any(), any(), any());
    }

    @ParameterizedTest
    @EnumSource(value = DeliveryStatus.class, names = {"PICKED_UP", "IN_TRANSIT", "DELIVERED", "FAILED"})
    void transporter_shouldBeAllowedToUpdatePermittedStatusesOnOwnDelivery(DeliveryStatus allowedStatus) throws Exception {
        DeliveryResponse assigned = sampleDelivery(DeliveryStatus.ASSIGNED, transporterId);
        DeliveryResponse updated = sampleDelivery(allowedStatus, transporterId);

        when(deliveryService.getDeliveryById(deliveryId)).thenReturn(assigned);
        when(deliveryService.updateDeliveryStatus(eq(deliveryId), any(UpdateDeliveryStatusRequest.class), eq(transporterId)))
                .thenReturn(updated);

        String failureReason = allowedStatus == DeliveryStatus.FAILED ? "Client absent" : null;
        mockMvc.perform(patch("/api/ms4/deliveries/{id}/status", deliveryId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateDeliveryStatusRequest(allowedStatus, failureReason))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(allowedStatus.name()));
    }

    @ParameterizedTest
    @EnumSource(value = DeliveryStatus.class, names = {"PENDING", "ASSIGNED", "CANCELLED"})
    void transporter_shouldBeForbiddenFromSettingAdminOnlyStatuses(DeliveryStatus forbiddenStatus) throws Exception {
        DeliveryResponse assigned = sampleDelivery(DeliveryStatus.ASSIGNED, transporterId);
        when(deliveryService.getDeliveryById(deliveryId)).thenReturn(assigned);

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/status", deliveryId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateDeliveryStatusRequest(forbiddenStatus, null))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verify(deliveryService, never()).updateDeliveryStatus(any(), any(), any());
    }

    @Test
    void nonUuidSubject_shouldBeRejectedWith403ForClientOrTransporter() throws Exception {
        DeliveryResponse delivery = sampleDelivery(DeliveryStatus.PENDING, null);
        when(deliveryService.getDeliveryById(deliveryId)).thenReturn(delivery);

        mockMvc.perform(get("/api/ms4/deliveries/{id}", deliveryId)
                        .with(authentication(jwtAuth("42", "CLIENT"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void unsupportedHttpMethod_shouldReturn405InsteadOf500() throws Exception {
        mockMvc.perform(delete("/api/ms4/deliveries/{id}", deliveryId)
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.error").value("Method Not Allowed"));
    }

    @Test
    void updateDeliveryInfo_shouldBeAdminOnly() throws Exception {
        UpdateDeliveryInfoRequest req = UpdateDeliveryInfoRequest.builder()
                .deliveryAddress("Sfax Centre")
                .build();
        DeliveryResponse updated = sampleDelivery(DeliveryStatus.PENDING, null);
        when(deliveryService.updateDeliveryInfo(eq(deliveryId), any(UpdateDeliveryInfoRequest.class), eq(adminId)))
                .thenReturn(updated);

        mockMvc.perform(patch("/api/ms4/deliveries/{id}", deliveryId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/ms4/deliveries/{id}", deliveryId)
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/ms4/deliveries/{id}", deliveryId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/ms4/deliveries/{id}", deliveryId)
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());
    }

    @Test
    void confirmReception_shouldAllowOnlyOwnerClient() throws Exception {
        DeliveryResponse inTransit = sampleDelivery(DeliveryStatus.IN_TRANSIT, transporterId);
        DeliveryResponse delivered = sampleDelivery(DeliveryStatus.DELIVERED, transporterId);

        when(deliveryService.getDeliveryById(deliveryId)).thenReturn(inTransit);
        when(deliveryService.confirmReception(deliveryId, clientId)).thenReturn(delivered);

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/confirm-reception", deliveryId))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/confirm-reception", deliveryId)
                        .with(authentication(jwtAuth(otherClientId.toString(), "CLIENT"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/confirm-reception", deliveryId)
                        .with(authentication(jwtAuth(adminId.toString(), "ADMIN"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/confirm-reception", deliveryId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/confirm-reception", deliveryId)
                        .with(authentication(jwtAuth("42", "CLIENT"))))
                .andExpect(status().isForbidden());

        verify(deliveryService, never()).confirmReception(eq(deliveryId), eq(otherClientId));

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/confirm-reception", deliveryId)
                        .with(authentication(jwtAuth(clientId.toString(), "CLIENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"));
    }

    @Test
    void transporter_shouldBeForbiddenFromUnassignedPendingAndOtherOrderAndUnsupportedRole() throws Exception {
        DeliveryResponse pending = sampleDelivery(DeliveryStatus.PENDING, null);
        DeliveryResponse otherAssigned = sampleDelivery(DeliveryStatus.ASSIGNED, otherTransporterId);

        when(deliveryService.getDeliveryById(deliveryId)).thenReturn(pending);
        when(deliveryService.getDeliveryByOrderId(orderId)).thenReturn(otherAssigned);

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/status", deliveryId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateDeliveryStatusRequest(DeliveryStatus.PICKED_UP, null))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/ms4/deliveries/order/{orderId}", orderId)
                        .with(authentication(jwtAuth(transporterId.toString(), "TRANSPORTEUR"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/ms4/deliveries/{id}", deliveryId)
                        .with(authentication(jwtAuth(UUID.randomUUID().toString(), "AGRICULTEUR"))))
                .andExpect(status().isForbidden());
    }
}

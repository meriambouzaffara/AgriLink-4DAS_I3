package com.agrilink.delivery.controller;

import com.agrilink.delivery.dto.request.AssignTransporterRequest;
import com.agrilink.delivery.dto.request.CreateDeliveryRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryStatusRequest;
import com.agrilink.delivery.dto.response.DeliveryResponse;
import com.agrilink.delivery.dto.response.TrackingEventResponse;
import com.agrilink.delivery.enums.DeliveryStatus;
import com.agrilink.delivery.exception.DeliveryNotFoundException;
import com.agrilink.delivery.exception.DuplicateDeliveryException;
import com.agrilink.delivery.exception.GlobalExceptionHandler;
import com.agrilink.delivery.exception.InvalidDeliveryOperationException;
import com.agrilink.delivery.exception.InvalidDeliveryStatusException;
import com.agrilink.delivery.security.DeliverySecurityService;
import com.agrilink.delivery.security.JwtAuthConverter;
import com.agrilink.delivery.security.SecurityConfig;
import com.agrilink.delivery.service.DeliveryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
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
class DeliveryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private DeliveryService deliveryService;

    @MockBean
    private JwtDecoder jwtDecoder;

    private static RequestPostProcessor adminJwt() {
        return jwt()
                .jwt(j -> j
                        .subject(UUID.randomUUID().toString())
                        .claim("realm_access", Map.of("roles", List.of("ADMIN"))))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    @Test
    void createDelivery_shouldReturn201Created() throws Exception {
        UUID deliveryId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        LocalDateTime expectedDate = LocalDateTime.now().plusDays(2);

        CreateDeliveryRequest request = CreateDeliveryRequest.builder()
                .orderId(orderId)
                .clientId(clientId)
                .deliveryAddress("Route de la Marsa, Tunis")
                .expectedDeliveryDate(expectedDate)
                .build();

        DeliveryResponse response = DeliveryResponse.builder()
                .id(deliveryId)
                .orderId(orderId)
                .clientId(clientId)
                .deliveryAddress("Route de la Marsa, Tunis")
                .expectedDeliveryDate(expectedDate)
                .status(DeliveryStatus.PENDING)
                .build();

        when(deliveryService.createDelivery(any(CreateDeliveryRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/ms4/deliveries")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(deliveryId.toString()))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void createDelivery_shouldReturn400WhenValidationFails() throws Exception {
        CreateDeliveryRequest invalidRequest = CreateDeliveryRequest.builder()
                .orderId(null)
                .clientId(UUID.randomUUID())
                .deliveryAddress("")
                .expectedDeliveryDate(LocalDateTime.now().minusDays(1))
                .build();

        mockMvc.perform(post("/api/ms4/deliveries")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.validationErrors.orderId").exists())
                .andExpect(jsonPath("$.validationErrors.deliveryAddress").exists())
                .andExpect(jsonPath("$.validationErrors.expectedDeliveryDate").exists());
    }

    @Test
    void createDelivery_shouldReturn409WhenDuplicateOrderId() throws Exception {
        CreateDeliveryRequest request = CreateDeliveryRequest.builder()
                .orderId(UUID.randomUUID())
                .clientId(UUID.randomUUID())
                .deliveryAddress("Sfax Centre")
                .expectedDeliveryDate(LocalDateTime.now().plusDays(3))
                .build();

        when(deliveryService.createDelivery(any(CreateDeliveryRequest.class)))
                .thenThrow(new DuplicateDeliveryException("Livraison déjà existante"));

        mockMvc.perform(post("/api/ms4/deliveries")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void getDeliveryById_shouldReturn200Or404Or400() throws Exception {
        UUID deliveryId = UUID.randomUUID();
        DeliveryResponse response = DeliveryResponse.builder()
                .id(deliveryId)
                .status(DeliveryStatus.PENDING)
                .build();

        when(deliveryService.getDeliveryById(deliveryId)).thenReturn(response);

        mockMvc.perform(get("/api/ms4/deliveries/{id}", deliveryId).with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(deliveryId.toString()));

        UUID missingId = UUID.randomUUID();
        when(deliveryService.getDeliveryById(missingId))
                .thenThrow(new DeliveryNotFoundException("Livraison introuvable"));

        mockMvc.perform(get("/api/ms4/deliveries/{id}", missingId).with(adminJwt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(get("/api/ms4/deliveries/not-a-uuid").with(adminJwt()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void getDeliveryByOrderId_shouldReturn200() throws Exception {
        UUID deliveryId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        DeliveryResponse response = DeliveryResponse.builder()
                .id(deliveryId)
                .orderId(orderId)
                .status(DeliveryStatus.ASSIGNED)
                .build();

        when(deliveryService.getDeliveryByOrderId(orderId)).thenReturn(response);

        mockMvc.perform(get("/api/ms4/deliveries/order/{orderId}", orderId).with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(orderId.toString()));
    }

    @Test
    void assignTransporter_shouldReturn200Or409() throws Exception {
        UUID deliveryId = UUID.randomUUID();
        UUID transporterId = UUID.randomUUID();
        AssignTransporterRequest request = AssignTransporterRequest.builder()
                .transporterId(transporterId)
                .build();

        DeliveryResponse response = DeliveryResponse.builder()
                .id(deliveryId)
                .transporterId(transporterId)
                .status(DeliveryStatus.ASSIGNED)
                .build();

        when(deliveryService.assignTransporter(eq(deliveryId), any(AssignTransporterRequest.class), any()))
                .thenReturn(response);

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/assign", deliveryId)
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.transporterId").value(transporterId.toString()));

        UUID assignedId = UUID.randomUUID();
        when(deliveryService.assignTransporter(eq(assignedId), any(AssignTransporterRequest.class), any()))
                .thenThrow(new InvalidDeliveryOperationException("Déjà affectée"));

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/assign", assignedId)
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void updateDeliveryStatus_shouldReturn200Or409() throws Exception {
        UUID deliveryId = UUID.randomUUID();
        UpdateDeliveryStatusRequest validRequest = UpdateDeliveryStatusRequest.builder()
                .status(DeliveryStatus.PICKED_UP)
                .build();

        DeliveryResponse existing = DeliveryResponse.builder()
                .id(deliveryId)
                .status(DeliveryStatus.ASSIGNED)
                .build();
        DeliveryResponse response = DeliveryResponse.builder()
                .id(deliveryId)
                .status(DeliveryStatus.PICKED_UP)
                .build();

        when(deliveryService.getDeliveryById(deliveryId)).thenReturn(existing);
        when(deliveryService.updateDeliveryStatus(eq(deliveryId), any(UpdateDeliveryStatusRequest.class), any()))
                .thenReturn(response);

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/status", deliveryId)
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PICKED_UP"));

        UpdateDeliveryStatusRequest invalidTransition = UpdateDeliveryStatusRequest.builder()
                .status(DeliveryStatus.DELIVERED)
                .build();
        when(deliveryService.updateDeliveryStatus(eq(deliveryId), any(UpdateDeliveryStatusRequest.class), any()))
                .thenThrow(new InvalidDeliveryStatusException("Transition refusée"));

        mockMvc.perform(patch("/api/ms4/deliveries/{id}/status", deliveryId)
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidTransition)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void getDeliveryTracking_shouldReturn200() throws Exception {
        UUID deliveryId = UUID.randomUUID();
        DeliveryResponse delivery = DeliveryResponse.builder()
                .id(deliveryId)
                .status(DeliveryStatus.PENDING)
                .build();
        List<TrackingEventResponse> events = List.of(
                TrackingEventResponse.builder()
                        .id(UUID.randomUUID())
                        .status(DeliveryStatus.PENDING)
                        .eventDate(LocalDateTime.now().minusHours(1))
                        .description("Livraison créée")
                        .build()
        );

        when(deliveryService.getDeliveryById(deliveryId)).thenReturn(delivery);
        when(deliveryService.getDeliveryTracking(deliveryId)).thenReturn(events);

        mockMvc.perform(get("/api/ms4/deliveries/{id}/tracking", deliveryId).with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    @Test
    void countActiveDeliveriesByTransporter_shouldReturn200OrZeroOr400OnInvalidUuid() throws Exception {
        UUID transporterId = UUID.randomUUID();
        when(deliveryService.countActiveDeliveriesByTransporter(transporterId)).thenReturn(2L);

        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}/active-count", transporterId)
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(content().string("2"));

        UUID idleTransporterId = UUID.randomUUID();
        when(deliveryService.countActiveDeliveriesByTransporter(idleTransporterId)).thenReturn(0L);

        mockMvc.perform(get("/api/ms4/deliveries/transporter/{transporterId}/active-count", idleTransporterId)
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(content().string("0"));

        mockMvc.perform(get("/api/ms4/deliveries/transporter/not-a-uuid/active-count")
                        .with(adminJwt()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}

package com.agrilink.order.controller;

import com.agrilink.order.client.UserMS1ResponseDTO;
import com.agrilink.order.client.UserManagementClient;
import com.agrilink.order.dto.OrderResponse;
import com.agrilink.order.entity.OrderStatus;
import com.agrilink.order.exception.GlobalExceptionHandler;
import com.agrilink.order.exception.ResourceNotFoundException;
import com.agrilink.order.identity.FeignCustomerIdentityResolver;
import com.agrilink.order.service.OrderService;
import feign.FeignException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OrderController.class)
@ActiveProfiles("integration")
@Import({FeignCustomerIdentityResolver.class, GlobalExceptionHandler.class})
class Ms7OrderLookupMvcTests {
    private static final String TOKEN = "Bearer valid.jwt.token";
    private static final UUID ORDER_UUID = UUID.fromString("7f72392a-92b4-43ef-b928-8311576b1001");

    @Autowired MockMvc mvc;
    @MockitoBean UserManagementClient users;
    @MockitoBean OrderService orders;

    @Test
    void returnsOnlyTheOrderOwnedByTheBearerCustomer() throws Exception {
        when(users.getConnectedUser(TOKEN)).thenReturn(customer(12L));
        when(orders.getOrder(42L, 12L)).thenReturn(new OrderResponse(42L, 12L,
                LocalDateTime.of(2026, 12, 10, 12, 0), new BigDecimal("65.000"),
                OrderStatus.CONFIRMED, List.of(), ORDER_UUID));

        mvc.perform(get("/api/orders/42").header("Authorization", TOKEN).header("X-Customer-Id", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.clientId").value(12))
                .andExpect(jsonPath("$.externalOrderId").value(ORDER_UUID.toString()));
        verify(users).getConnectedUser(TOKEN);
        verify(orders).getOrder(42L, 12L);
        verifyNoMoreInteractions(orders);
    }

    @Test
    void missingAndForeignOrdersAreIndistinguishableToTheCaller() throws Exception {
        when(users.getConnectedUser(TOKEN)).thenReturn(customer(12L));
        when(orders.getOrder(99L, 12L)).thenThrow(new ResourceNotFoundException("Order 99 not found"));
        when(orders.getOrder(42L, 12L)).thenThrow(new ResourceNotFoundException("Order 42 not found"));

        mvc.perform(get("/api/orders/99").header("Authorization", TOKEN))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/orders/42").header("Authorization", TOKEN))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsMissingMalformedAndMs1RejectedAuthorization() throws Exception {
        mvc.perform(get("/api/orders/42").header("X-Customer-Id", "12"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders/42").header("Authorization", "Bearer one two"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(users, orders);

        FeignException rejected = mock(FeignException.class);
        when(rejected.status()).thenReturn(401);
        when(users.getConnectedUser(TOKEN)).thenThrow(rejected);
        mvc.perform(get("/api/orders/42").header("Authorization", TOKEN))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(orders);
    }

    @Test
    void rejectsInvalidOrderIdentifier() throws Exception {
        mvc.perform(get("/api/orders/not-an-id").header("Authorization", TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid path parameter: id"));
        verifyNoInteractions(users, orders);
    }

    @Test
    void reportsMs1UnavailabilityWithoutLookingUpAnOrder() throws Exception {
        FeignException unavailable = mock(FeignException.class);
        when(unavailable.status()).thenReturn(503);
        when(users.getConnectedUser(TOKEN)).thenThrow(unavailable);

        mvc.perform(get("/api/orders/42").header("Authorization", TOKEN))
                .andExpect(status().isServiceUnavailable());
        verifyNoInteractions(orders);
    }

    private UserMS1ResponseDTO customer(Long id) {
        return new UserMS1ResponseDTO(id, "b92eaa21-f963-4934-923d-80d35f861234", "CLIENT", "ACTIVE", "Tunis");
    }
}

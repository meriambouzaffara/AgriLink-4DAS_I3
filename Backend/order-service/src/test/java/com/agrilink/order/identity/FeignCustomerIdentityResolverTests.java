package com.agrilink.order.identity;

import com.agrilink.order.client.UserMS1ResponseDTO;
import com.agrilink.order.client.UserManagementClient;
import com.agrilink.order.controller.OrderController;
import com.agrilink.order.exception.IdentityServiceUnavailableException;
import com.agrilink.order.exception.ResourceNotFoundException;
import com.agrilink.order.exception.UnauthorizedException;
import com.agrilink.order.service.OrderService;
import com.agrilink.order.dto.OrderRequest;
import com.agrilink.order.dto.OrderResponse;
import com.agrilink.order.dto.OrderItemRequest;
import feign.FeignException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class FeignCustomerIdentityResolverTests {
    private static final String TOKEN = "Bearer valid.jwt.token";
    private static final UUID CUSTOMER_UUID = UUID.fromString("b92eaa21-f963-4934-923d-80d35f861234");

    private UserManagementClient users;
    private FeignCustomerIdentityResolver resolver;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        users = mock(UserManagementClient.class);
        resolver = new FeignCustomerIdentityResolver(users);
        request = new MockHttpServletRequest();
    }

    @Test
    void forwardsOriginalBearerTokenAndReturnsActiveCustomerId() {
        request.addHeader("Authorization", TOKEN);
        request.addHeader("X-Customer-Id", "999");
        when(users.getConnectedUser(TOKEN)).thenReturn(profile(12L, "CLIENT", "ACTIVE"));

        assertEquals(12L, resolver.currentCustomerId(request));
        verify(users).getConnectedUser(TOKEN);
    }

    @Test
    void exposesAuthenticatedMs1AddressForOrderCreationFallback() {
        request.addHeader("Authorization", TOKEN);
        when(users.getConnectedUser(TOKEN)).thenReturn(new UserMS1ResponseDTO(12L, "CLIENT", "ACTIVE", "Tunis, Tunisia"));
        assertEquals(new CustomerIdentity(12L, "Tunis, Tunisia"), resolver.currentCustomer(request));
        verify(users, times(1)).getConnectedUser(TOKEN);
    }

    @Test
    void validatesKeycloakUuidFromAuthenticatedMs1Profile() {
        request.addHeader("Authorization", TOKEN);
        when(users.getConnectedUser(TOKEN)).thenReturn(new UserMS1ResponseDTO(12L,
                CUSTOMER_UUID.toString(), "CLIENT", "ACTIVE", "Tunis, Tunisia"));
        assertEquals(CUSTOMER_UUID, resolver.currentCustomer(request).externalCustomerId());
        assertEquals(12L, resolver.currentCustomer(request).id());
    }

    @Test
    void missingOrMalformedKeycloakIdCannotBecomeExternalCustomerId() {
        request.addHeader("Authorization", TOKEN);
        when(users.getConnectedUser(TOKEN)).thenReturn(new UserMS1ResponseDTO(12L,
                null, "CLIENT", "ACTIVE", "Tunis"));
        assertNull(resolver.currentCustomer(request).externalCustomerId());
        when(users.getConnectedUser(TOKEN)).thenReturn(new UserMS1ResponseDTO(12L,
                "not-a-uuid", "CLIENT", "ACTIVE", "Tunis"));
        assertNull(resolver.currentCustomer(request).externalCustomerId());
    }

    @Test
    void controllerForwardsOnlyMs1VerifiedCustomerUuid() {
        request.addHeader("Authorization", TOKEN);
        request.setRequestURI("/api/orders");
        when(users.getConnectedUser(TOKEN)).thenReturn(new UserMS1ResponseDTO(12L,
                CUSTOMER_UUID.toString(), "CLIENT", "ACTIVE", "Tunis"));
        OrderService orders = mock(OrderService.class);
        when(orders.createOrder(eq(12L), eq(CUSTOMER_UUID), any())).thenReturn(new OrderResponse(
                125L, 12L, null, BigDecimal.ZERO, null, List.of()));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            new OrderController(orders, resolver).create(new OrderRequest(List.of(
                    new OrderItemRequest(101L, BigDecimal.ONE))), request);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
        verify(orders).createOrder(eq(12L), eq(CUSTOMER_UUID), any());
    }

    @Test
    void orderCreationUsesMs1AddressWhenRequestOmitsIt() {
        request.addHeader("Authorization", TOKEN);
        request.setRequestURI("/api/orders");
        when(users.getConnectedUser(TOKEN)).thenReturn(new UserMS1ResponseDTO(12L, "CLIENT", "ACTIVE", "Tunis, Tunisia"));
        OrderService orders = mock(OrderService.class);
        when(orders.createOrder(eq(12L), isNull(), any())).thenReturn(new OrderResponse(125L, 12L, null,
                BigDecimal.ZERO, null, List.of()));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            new OrderController(orders, resolver).create(new OrderRequest(List.of(
                    new OrderItemRequest(101L, BigDecimal.ONE))), request);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
        ArgumentCaptor<OrderRequest> captured = ArgumentCaptor.forClass(OrderRequest.class);
        verify(orders).createOrder(eq(12L), isNull(), captured.capture());
        assertEquals("Tunis, Tunisia", captured.getValue().deliveryAddress());
        verify(users, times(1)).getConnectedUser(TOKEN);
    }

    @Test
    void missingAuthorizationNeverFallsBackToCustomerHeader() {
        request.addHeader("X-Customer-Id", "12");
        assertThrows(UnauthorizedException.class, () -> resolver.currentCustomerId(request));
        verifyNoInteractions(users);
    }

    @Test
    void malformedAuthorizationIsRejectedBeforeCallingMs1() {
        for (String header : new String[]{"Basic credentials", "Bearer", "Bearer ", "Bearer one two"}) {
            request = new MockHttpServletRequest();
            request.addHeader("Authorization", header);
            assertThrows(UnauthorizedException.class, () -> resolver.currentCustomerId(request));
        }
        verifyNoInteractions(users);
    }

    @Test
    void ms1RejectingInvalidOrExpiredTokenIsUnauthorized() {
        request.addHeader("Authorization", TOKEN);
        FeignException rejected = mock(FeignException.class);
        when(rejected.status()).thenReturn(401);
        when(users.getConnectedUser(TOKEN)).thenThrow(rejected);
        assertThrows(UnauthorizedException.class, () -> resolver.currentCustomerId(request));
    }

    @Test
    void wrongRoleAndInactiveStatusAreRejected() {
        request.addHeader("Authorization", TOKEN);
        when(users.getConnectedUser(TOKEN)).thenReturn(profile(12L, "AGRICULTEUR", "ACTIVE"));
        assertThrows(UnauthorizedException.class, () -> resolver.currentCustomerId(request));
        when(users.getConnectedUser(TOKEN)).thenReturn(profile(12L, "CLIENT", "INACTIVE"));
        assertThrows(UnauthorizedException.class, () -> resolver.currentCustomerId(request));
    }

    @Test
    void missingOrInvalidIdentityIsRejected() {
        request.addHeader("Authorization", TOKEN);
        when(users.getConnectedUser(TOKEN)).thenReturn(null);
        assertThrows(UnauthorizedException.class, () -> resolver.currentCustomerId(request));
        when(users.getConnectedUser(TOKEN)).thenReturn(profile(null, "CLIENT", "ACTIVE"));
        assertThrows(UnauthorizedException.class, () -> resolver.currentCustomerId(request));
        when(users.getConnectedUser(TOKEN)).thenReturn(profile(0L, "CLIENT", "ACTIVE"));
        assertThrows(UnauthorizedException.class, () -> resolver.currentCustomerId(request));
    }

    @Test
    void ms1UnavailabilityIsServiceUnavailable() {
        request.addHeader("Authorization", TOKEN);
        FeignException unavailable = mock(FeignException.class);
        when(unavailable.status()).thenReturn(503);
        when(users.getConnectedUser(TOKEN)).thenThrow(unavailable);
        assertThrows(IdentityServiceUnavailableException.class, () -> resolver.currentCustomerId(request));
    }

    @Test
    void historyOwnershipStillUsesResolvedCustomerId() {
        request.addHeader("Authorization", TOKEN);
        when(users.getConnectedUser(TOKEN)).thenReturn(profile(12L, "CLIENT", "ACTIVE"));
        OrderService orders = mock(OrderService.class);
        OrderController controller = new OrderController(orders, resolver);

        assertThrows(ResourceNotFoundException.class, () -> controller.history(99L, request));
        verifyNoInteractions(orders);
    }

    private UserMS1ResponseDTO profile(Long id, String role, String status) {
        return new UserMS1ResponseDTO(id, role, status);
    }
}

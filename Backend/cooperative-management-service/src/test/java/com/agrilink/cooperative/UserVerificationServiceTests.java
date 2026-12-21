package com.agrilink.cooperative;

import com.agrilink.cooperative.dto.external.UserRemoteDto;
import com.agrilink.cooperative.exception.ForbiddenException;
import com.agrilink.cooperative.openfeign.UserManagementClient;
import com.agrilink.cooperative.service.UserVerificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserVerificationServiceTests {

    @Mock
    private UserManagementClient userManagementClient;

    @Test
    void acceptsActiveUserWithRequiredRole() {
        UserRemoteDto user = new UserRemoteDto(
                1L, "keycloak-user-id", "Test", "Client", null, null, "CLIENT", "ACTIVE");
        when(userManagementClient.getCurrentUser()).thenReturn(user);

        UserRemoteDto verified = new UserVerificationService(userManagementClient)
                .getVerifiedActiveUser("CLIENT");

        assertEquals(1L, verified.id());
    }

    @Test
    void rejectsActiveUserWithWrongRole() {
        when(userManagementClient.getCurrentUser()).thenReturn(new UserRemoteDto(
                1L, "keycloak-user-id", "Test", "Farmer", null, null, "AGRICULTEUR", "ACTIVE"));

        assertThrows(ForbiddenException.class, () ->
                new UserVerificationService(userManagementClient).getVerifiedActiveUser("CLIENT"));
    }
}

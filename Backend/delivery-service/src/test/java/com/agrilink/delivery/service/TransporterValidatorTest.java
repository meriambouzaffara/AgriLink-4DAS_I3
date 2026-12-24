package com.agrilink.delivery.service;

import com.agrilink.delivery.client.UserManagementClient;
import com.agrilink.delivery.dto.external.UserSummaryResponse;
import com.agrilink.delivery.exception.InvalidDeliveryOperationException;
import com.agrilink.delivery.exception.TransporterNotFoundException;
import com.agrilink.delivery.exception.UserServiceUnavailableException;
import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import feign.RetryableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransporterValidatorTest {

    @Mock
    private UserManagementClient userManagementClient;

    private TransporterValidator validator;
    private UUID transporterId;

    @BeforeEach
    void setUp() {
        validator = new TransporterValidator(userManagementClient);
        transporterId = UUID.randomUUID();
    }

    private Request dummyRequest() {
        return Request.create(
                Request.HttpMethod.GET,
                "http://user-management-service/api/ms1/users/keycloak/" + transporterId,
                Map.of(),
                null,
                StandardCharsets.UTF_8,
                new RequestTemplate()
        );
    }

    @Test
    void validateTransporter_shouldPassForActiveTransporterWithMatchingUuid() {
        when(userManagementClient.getUserSummaryByKeycloakId(transporterId.toString()))
                .thenReturn(new UserSummaryResponse(
                        transporterId.toString(),
                        "Ali",
                        "Ben Salah",
                        "20123456",
                        "Tunis",
                        "TRANSPORTEUR",
                        "ACTIVE"
                ));

        assertThatCode(() -> validator.validateTransporter(transporterId))
                .doesNotThrowAnyException();
    }

    @Test
    void validateTransporter_shouldThrowNotFoundWhenMs1Returns404OrNull() {
        when(userManagementClient.getUserSummaryByKeycloakId(transporterId.toString()))
                .thenThrow(new FeignException.NotFound("Not found", dummyRequest(), null, Map.of()));

        assertThatThrownBy(() -> validator.validateTransporter(transporterId))
                .isInstanceOf(TransporterNotFoundException.class);

        doReturn(null).when(userManagementClient).getUserSummaryByKeycloakId(transporterId.toString());

        assertThatThrownBy(() -> validator.validateTransporter(transporterId))
                .isInstanceOf(TransporterNotFoundException.class);
    }

    @Test
    void validateTransporter_shouldRejectInactiveUser() {
        when(userManagementClient.getUserSummaryByKeycloakId(transporterId.toString()))
                .thenReturn(new UserSummaryResponse(
                        transporterId.toString(), "Ali", "Ben", null, null, "TRANSPORTEUR", "INACTIVE"
                ));

        assertThatThrownBy(() -> validator.validateTransporter(transporterId))
                .isInstanceOf(InvalidDeliveryOperationException.class)
                .hasMessageContaining("actif");
    }

    @Test
    void validateTransporter_shouldRejectWrongRole() {
        when(userManagementClient.getUserSummaryByKeycloakId(transporterId.toString()))
                .thenReturn(new UserSummaryResponse(
                        transporterId.toString(), "Ali", "Ben", null, null, "CLIENT", "ACTIVE"
                ));

        assertThatThrownBy(() -> validator.validateTransporter(transporterId))
                .isInstanceOf(InvalidDeliveryOperationException.class)
                .hasMessageContaining("TRANSPORTEUR");
    }

    @Test
    void validateTransporter_shouldRejectNonUuidOrMismatchedKeycloakId() {
        when(userManagementClient.getUserSummaryByKeycloakId(transporterId.toString()))
                .thenReturn(new UserSummaryResponse(
                        "42", "Ali", "Ben", null, null, "TRANSPORTEUR", "ACTIVE"
                ));

        assertThatThrownBy(() -> validator.validateTransporter(transporterId))
                .isInstanceOf(InvalidDeliveryOperationException.class)
                .hasMessageContaining("UUID");

        when(userManagementClient.getUserSummaryByKeycloakId(transporterId.toString()))
                .thenReturn(new UserSummaryResponse(
                        UUID.randomUUID().toString(), "Ali", "Ben", null, null, "TRANSPORTEUR", "ACTIVE"
                ));

        assertThatThrownBy(() -> validator.validateTransporter(transporterId))
                .isInstanceOf(InvalidDeliveryOperationException.class)
                .hasMessageContaining("Incohérence");
    }

    @Test
    void validateTransporter_shouldThrowServiceUnavailableOnTimeoutOrMs1Failure() {
        when(userManagementClient.getUserSummaryByKeycloakId(transporterId.toString()))
                .thenThrow(new RetryableException(
                        -1, "Timeout", Request.HttpMethod.GET, (Long) null, dummyRequest()
                ));

        assertThatThrownBy(() -> validator.validateTransporter(transporterId))
                .isInstanceOf(UserServiceUnavailableException.class);

        doThrow(new FeignException.InternalServerError("MS1 error", dummyRequest(), null, Map.of()))
                .when(userManagementClient).getUserSummaryByKeycloakId(transporterId.toString());

        assertThatThrownBy(() -> validator.validateTransporter(transporterId))
                .isInstanceOf(UserServiceUnavailableException.class);

        doThrow(new FeignException.Forbidden("Forbidden", dummyRequest(), null, Map.of()))
                .when(userManagementClient).getUserSummaryByKeycloakId(transporterId.toString());

        assertThatThrownBy(() -> validator.validateTransporter(transporterId))
                .isInstanceOf(UserServiceUnavailableException.class);
    }
}

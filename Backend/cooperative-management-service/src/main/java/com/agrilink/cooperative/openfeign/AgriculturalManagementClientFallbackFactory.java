package com.agrilink.cooperative.openfeign;

import com.agrilink.cooperative.dto.external.ProduitRemoteDto;
import com.agrilink.cooperative.dto.external.RecolteRemoteDto;
import com.agrilink.cooperative.dto.external.ReservationQuantiteRequest;
import com.agrilink.cooperative.dto.external.ReservationQuantiteResponse;
import com.agrilink.cooperative.exception.RemoteServiceUnavailableException;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class AgriculturalManagementClientFallbackFactory
        implements FallbackFactory<AgriculturalManagementClient> {

    @Override
    public AgriculturalManagementClient create(Throwable cause) {
        return new AgriculturalManagementClient() {
            @Override
            public ProduitRemoteDto getProduitById(UUID id) {
                throw unavailable(cause);
            }

            @Override
            public RecolteRemoteDto getRecolteById(UUID id) {
                throw unavailable(cause);
            }

            @Override
            public ReservationQuantiteResponse reserverQuantite(
                    UUID id,
                    ReservationQuantiteRequest request
            ) {
                throw unavailable(cause);
            }

            private RemoteServiceUnavailableException unavailable(Throwable failure) {
                if (failure instanceof RuntimeException runtimeException) {
                    throw runtimeException;
                }
                return new RemoteServiceUnavailableException("MS2 est indisponible.", failure);
            }
        };
    }
}

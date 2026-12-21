package com.agrilink.cooperative.openfeign;

import com.agrilink.cooperative.dto.external.ProduitRemoteDto;
import com.agrilink.cooperative.dto.external.RecolteRemoteDto;
import com.agrilink.cooperative.dto.external.ReservationQuantiteRequest;
import com.agrilink.cooperative.dto.external.ReservationQuantiteResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.UUID;

@FeignClient(
        name = "agricultural-management-service",
        configuration = {FeignRetryConfig.class, FeignUserClientConfig.class},
        fallbackFactory = AgriculturalManagementClientFallbackFactory.class
)
public interface AgriculturalManagementClient {

    @GetMapping("/api/ms2/products/{id}")
    ProduitRemoteDto getProduitById(@PathVariable("id") UUID id);

    @GetMapping("/api/ms2/recoltes/{id}")
    RecolteRemoteDto getRecolteById(@PathVariable("id") UUID id);

    @PostMapping("/api/ms2/recoltes/{id}/reserver")
    ReservationQuantiteResponse reserverQuantite(
            @PathVariable("id") UUID id,
            @RequestBody ReservationQuantiteRequest request
    );
}

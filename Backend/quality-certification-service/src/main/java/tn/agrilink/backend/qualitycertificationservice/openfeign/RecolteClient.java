package tn.agrilink.backend.qualitycertificationservice.openfeign;
import tn.agrilink.backend.qualitycertificationservice.dto.RecolteRemoteDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;
import java.util.UUID;

@FeignClient(name = "agricultural-management-service")
public interface RecolteClient {

    @GetMapping("/api/ms2/recoltes/{id}")
    RecolteRemoteDTO getRecolteById(@PathVariable("id") UUID id);

    @GetMapping("/api/ms2/recoltes")
    List<RecolteRemoteDTO> getAllRecoltes();
}
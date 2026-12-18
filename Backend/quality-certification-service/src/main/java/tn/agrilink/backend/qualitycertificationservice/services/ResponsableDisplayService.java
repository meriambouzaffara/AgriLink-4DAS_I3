package tn.agrilink.backend.qualitycertificationservice.services;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tn.agrilink.backend.qualitycertificationservice.dto.ControleQualiteDTO;
import tn.agrilink.backend.qualitycertificationservice.dto.ResponsableRemoteDTO;
import tn.agrilink.backend.qualitycertificationservice.openfeign.UserManagementClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ResponsableDisplayService {

    private final UserManagementClient userManagementClient;

    public List<ControleQualiteDTO> enrichir(List<ControleQualiteDTO> controles) {
        // Une seule recherche par responsable pour cette liste.
        Map<Long, Optional<ResponsableRemoteDTO>> responsables = new HashMap<>();
        controles.forEach(controle -> enrichir(controle, responsables));
        return controles;
    }

    public ControleQualiteDTO enrichir(ControleQualiteDTO controle) {
        enrichir(controle, new HashMap<>());
        return controle;
    }

    private void enrichir(ControleQualiteDTO controle,
                         Map<Long, Optional<ResponsableRemoteDTO>> responsables) {
        Long id = controle.getIdResponsable();
        if (id == null) {
            return;
        }
        responsables.computeIfAbsent(id, this::chercher).ifPresent(responsable -> {
            controle.setResponsableFirstName(responsable.firstName());
            controle.setResponsableLastName(responsable.lastName());
        });
    }

    private Optional<ResponsableRemoteDTO> chercher(Long id) {
        try {
            return Optional.ofNullable(userManagementClient.getUserById(id));
        } catch (FeignException ex) {
            // Le contrôle reste consultable si le profil distant est indisponible.
            log.warn("Profil du responsable {} non disponible dans MS1 (HTTP {}).", id, ex.status());
            return Optional.empty();
        }
    }
}

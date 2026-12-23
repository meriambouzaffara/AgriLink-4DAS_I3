package tn.agrilink.backend.qualitycertificationservice.services;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tn.agrilink.backend.qualitycertificationservice.dto.ControleQualiteDTO;
import tn.agrilink.backend.qualitycertificationservice.dto.ResponsableRemoteDTO;
import tn.agrilink.backend.qualitycertificationservice.dto.UserRemoteDTO;
import tn.agrilink.backend.qualitycertificationservice.openfeign.UserManagementClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Slf4j
public class ResponsableDisplayService {

    private final UserManagementClient userManagementClient;
    private final UserVerificationService userVerificationService;

    public ResponsableDisplayService(UserManagementClient userManagementClient) {
        this(userManagementClient, null);
    }

    @Autowired
    public ResponsableDisplayService(
            UserManagementClient userManagementClient,
            UserVerificationService userVerificationService) {
        this.userManagementClient = userManagementClient;
        this.userVerificationService = userVerificationService;
    }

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
        Optional<ResponsableRemoteDTO> currentUserMatch = matchCurrentVerifiedUser(id);
        if (currentUserMatch.isPresent()) {
            return currentUserMatch;
        }
        try {
            return Optional.ofNullable(userManagementClient.getUserById(id));
        } catch (FeignException ex) {
            // Le contrôle reste consultable si le profil distant est indisponible ou réservé ADMIN.
            log.warn("Profil du responsable {} non disponible dans MS1 (HTTP {}).", id, ex.status());
            return Optional.empty();
        }
    }

    private Optional<ResponsableRemoteDTO> matchCurrentVerifiedUser(Long id) {
        if (userVerificationService == null) {
            return Optional.empty();
        }
        try {
            UserRemoteDTO current = userVerificationService.verifyResponsableQualite();
            if (current != null && id.equals(current.getId())) {
                return Optional.of(new ResponsableRemoteDTO(
                        current.getId(),
                        current.getFirstName(),
                        current.getLastName()
                ));
            }
        } catch (RuntimeException ex) {
            log.debug("Profil courant non exploitable pour enrichissement responsable {} : {}", id, ex.getMessage());
        }
        return Optional.empty();
    }
}

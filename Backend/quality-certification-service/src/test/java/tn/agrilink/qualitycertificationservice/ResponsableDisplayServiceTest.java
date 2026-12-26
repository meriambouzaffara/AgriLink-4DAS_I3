package tn.agrilink.qualitycertificationservice;

import feign.FeignException;
import org.junit.jupiter.api.Test;
import tn.agrilink.backend.qualitycertificationservice.dto.ControleQualiteDTO;
import tn.agrilink.backend.qualitycertificationservice.dto.ResponsableRemoteDTO;
import tn.agrilink.backend.qualitycertificationservice.dto.UserRemoteDTO;
import tn.agrilink.backend.qualitycertificationservice.openfeign.UserManagementClient;
import tn.agrilink.backend.qualitycertificationservice.services.ResponsableDisplayService;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ResponsableDisplayServiceTest {

    private final TestUserClient client = new TestUserClient();
    private final ResponsableDisplayService service = new ResponsableDisplayService(client);

    @Test
    void enrichitUneSeuleFoisParResponsable() {
        ControleQualiteDTO premier = controle(4L);
        ControleQualiteDTO second = controle(4L);
        client.profile = new ResponsableRemoteDTO(4L, "Prénom", "Nom");

        service.enrichir(List.of(premier, second));

        assertEquals("Prénom", premier.getResponsableFirstName());
        assertEquals("Nom", second.getResponsableLastName());
        assertEquals(4L, second.getIdResponsable());
        assertEquals(1, client.calls);
    }

    @Test
    void conserveIdentifiantSiProfilIndisponible() {
        ControleQualiteDTO controle = controle(4L);
        client.unavailable = true;

        service.enrichir(controle);

        assertEquals(4L, controle.getIdResponsable());
        assertNull(controle.getResponsableFirstName());
    }

    private ControleQualiteDTO controle(Long id) {
        ControleQualiteDTO controle = new ControleQualiteDTO();
        controle.setIdResponsable(id);
        return controle;
    }

    private static class TestUserClient implements UserManagementClient {
        private ResponsableRemoteDTO profile;
        private boolean unavailable;
        private int calls;

        @Override
        public UserRemoteDTO getCurrentUser() {
            return null;
        }

        @Override
        public ResponsableRemoteDTO getUserById(Long id) {
            calls++;
            if (unavailable) {
                throw new ProfileUnavailable();
            }
            return profile;
        }

        @Override
        public UserRemoteDTO getUserByKeycloakId(String keycloakId) {
            return null;
        }
    }

    private static class ProfileUnavailable extends FeignException {
        ProfileUnavailable() {
            super(503, "MS1 indisponible");
        }
    }
}

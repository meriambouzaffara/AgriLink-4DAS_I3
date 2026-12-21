
package tn.agrilink.backend.qualitycertificationservice.services;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.agrilink.backend.qualitycertificationservice.dto.ControleQualiteDTO;
import tn.agrilink.backend.qualitycertificationservice.entity.ControleQualite;
import tn.agrilink.backend.qualitycertificationservice.enums.StatutControle;
import tn.agrilink.backend.qualitycertificationservice.exception.BusinessException;
import tn.agrilink.backend.qualitycertificationservice.exception.ResourceNotFoundException;
import tn.agrilink.backend.qualitycertificationservice.mapper.ControleQualiteMapper;
import tn.agrilink.backend.qualitycertificationservice.repository.ControleQualiteRepository;
//les imports de openfeign ducommunication synchrone entrems6 et ms2
import tn.agrilink.backend.qualitycertificationservice.openfeign.RecolteClient;
import tn.agrilink.backend.qualitycertificationservice.dto.RecolteRemoteDTO;
import feign.FeignException;
import tn.agrilink.backend.qualitycertificationservice.exception.ServiceUnavailableException;
import tn.agrilink.backend.qualitycertificationservice.services.UserVerificationService;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@AllArgsConstructor
public class ControleQualiteService implements IControleQualiteService {

    private final ControleQualiteRepository repo;
    private final ControleQualiteMapper mapper;
    private final RecolteClient recolteClient;
    private final UserVerificationService userVerificationService;
    private final SuiviRecolteQualiteService suiviService;
    private final ResponsableDisplayService responsableDisplayService;

    // Vérifier les informations obligatoires
    private void validerDonnees(ControleQualiteDTO dto) {

        if (dto == null) {
            throw new BusinessException("Les données du contrôle sont obligatoires.");
        }

        if (dto.getDateControle() == null) {
            throw new BusinessException("La date du contrôle est obligatoire.");
        }

        if (dto.getTypeControle() == null) {
            throw new BusinessException("Le type de contrôle est obligatoire.");
        }

        if (dto.getRecolteId() == null) {
            throw new BusinessException("L'identifiant de la récolte est obligatoire.");
        }

    }

    // Ajouter un contrôle
    @Override
    @Transactional
    public ControleQualiteDTO add(ControleQualiteDTO dto) {

        // 1. Vérifier les données reçues
        validerDonnees(dto);

        // 2. Vérifier le statut initial
        if (dto.getStatut() != null
                && dto.getStatut() != StatutControle.EN_COURS) {

            throw new BusinessException(
                    "Un nouveau contrôle doit commencer avec le statut EN_COURS."
            );
        }

        // 3. La décision sera renseignée pendant le contrôle
        if (dto.getDecision() != null) {
            throw new BusinessException(
                    "La décision qualité doit être renseignée pendant le contrôle."
            );
        }

        // 4. Vérification synchrone de l'existence de la récolte dans MS2
        try {
            RecolteRemoteDTO recolte =
                    recolteClient.getRecolteById(dto.getRecolteId());

            if (recolte == null || recolte.getId() == null) {
                throw new ResourceNotFoundException(
                        "Récolte introuvable dans MS2 avec ID : " + dto.getRecolteId()
                );
            }

        } catch (FeignException ex) {

            if (ex.status() == 404) {
                throw new ResourceNotFoundException(
                        "Récolte introuvable dans MS2 avec ID : " + dto.getRecolteId()
                );
            }

            if (ex.status() >= 500 || ex.status() == -1) {
                throw new ServiceUnavailableException(
                        "Le service MS2 est indisponible. Réessayez plus tard."
                );
            }

            throw new BusinessException(
                    "La vérification de la récolte dans MS2 a échoué."
            );
        }

        // 5. Convertir le DTO en entité
        ControleQualite controle = mapper.toEntity(dto);
        // L'identité vérifiée auprès de MS1 est la seule source de l'auteur.
        controle.setIdResponsable(userVerificationService.getVerifiedResponsableId());

        // 6. Génération automatique de l'identifiant
        controle.setIdControle(null);

        // 7. Définir le statut initial
        controle.setStatut(StatutControle.EN_COURS);

        // 8. Enregistrer le contrôle dans MS6
        ControleQualite saved = repo.save(controle);
        suiviService.recalculerStatut(saved.getRecolteId());

        return mapper.toDTO(saved);
    }

    // Modifier un contrôle
    @Override
    @Transactional
    public ControleQualiteDTO update(Long id, ControleQualiteDTO dto) {

        ControleQualite existing = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Contrôle qualité introuvable avec ID : " + id
                ));

        // Seul un contrôle en cours peut être modifié
        if (existing.getStatut() != StatutControle.EN_COURS) {
            throw new BusinessException(
                    "Impossible de modifier un contrôle terminé ou annulé."
            );
        }

        validerDonnees(dto);

        // PUT ne permet pas de changer le statut
        if (dto.getStatut() != null
                && dto.getStatut() != StatutControle.EN_COURS) {

            throw new BusinessException(
                    "Utilisez l'endpoint de changement de statut."
            );
        }

        // La récolte associée ne peut pas être changée
        if (!existing.getRecolteId().equals(dto.getRecolteId())) {
            throw new BusinessException(
                    "La récolte associée à un contrôle ne peut pas être modifiée."
            );
        }

        existing.setDateControle(dto.getDateControle());
        existing.setTypeControle(dto.getTypeControle());
        existing.setDecision(dto.getDecision());
        existing.setObservations(dto.getObservations());

        ControleQualite saved = repo.save(existing);
        suiviService.recalculerStatut(saved.getRecolteId());

        return mapper.toDTO(saved);
    }

    // Consulter un contrôle par ID
    @Override
    public ControleQualiteDTO retrieve(Long id) {

        ControleQualite controle = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Contrôle qualité introuvable avec ID : " + id
                ));

        return responsableDisplayService.enrichir(mapper.toDTO(controle));
    }

    // Consulter tous les contrôles
    @Override
    public List<ControleQualiteDTO> retrieveAll() {

        List<ControleQualiteDTO> controles = repo.findAll()
                .stream()
                .map(mapper::toDTO)
                .toList();
        return responsableDisplayService.enrichir(controles);
    }

    // Annuler un contrôle
    @Override
    @Transactional
    public void cancel(Long id) {

        ControleQualite controle = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Contrôle qualité introuvable avec ID : " + id
                ));

        // Une annulation répétée ne modifie pas les données
        if (controle.getStatut() == StatutControle.ANNULE) {
            suiviService.recalculerStatut(controle.getRecolteId());
            return;
        }

        // Un contrôle terminé ne peut plus être annulé
        if (controle.getStatut() == StatutControle.TERMINE) {
            throw new BusinessException(
                    "Impossible d'annuler un contrôle déjà terminé."
            );
        }

        controle.setStatut(StatutControle.ANNULE);

        repo.save(controle);
        suiviService.recalculerStatut(controle.getRecolteId());
    }

    // Changer le statut d'un contrôle
    @Override
    @Transactional
    public ControleQualiteDTO changerStatut(
            Long id,
            StatutControle statut) {

        ControleQualite controle = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Contrôle qualité introuvable avec ID : " + id
                ));

        if (statut == null) {
            throw new BusinessException("Le statut est obligatoire.");
        }

        // Éviter une modification inutile si le statut est déjà identique
        if (controle.getStatut() == statut) {
            return mapper.toDTO(controle);
        }

        // Seul EN_COURS peut évoluer
        if (controle.getStatut() != StatutControle.EN_COURS) {
            throw new BusinessException(
                    "Impossible de modifier le statut d'un contrôle terminé ou annulé."
            );
        }

        // L'annulation possède son propre endpoint
        if (statut == StatutControle.ANNULE) {
            throw new BusinessException(
                    "Utilisez l'endpoint d'annulation pour annuler un contrôle."
            );
        }

        // La seule transition autorisée est EN_COURS vers TERMINE
        if (statut != StatutControle.TERMINE) {
            throw new BusinessException(
                    "La seule transition autorisée est EN_COURS vers TERMINE."
            );
        }

        // Une décision est obligatoire avant de terminer
        if (controle.getDecision() == null) {
            throw new BusinessException(
                    "Une décision qualité est obligatoire pour terminer le contrôle."
            );
        }

        controle.setStatut(StatutControle.TERMINE);

        ControleQualite saved = repo.save(controle);
        suiviService.recalculerStatut(saved.getRecolteId());
        return mapper.toDTO(saved);
    }

    // Consulter l'historique d'une récolte
    @Override
    public List<ControleQualiteDTO> historique(UUID recolteId) {

        if (recolteId == null) {
            throw new BusinessException(
                    "L'identifiant de la récolte est obligatoire."
            );
        }

        return repo.findByRecolteId(recolteId)
                .stream()
                .map(mapper::toDTO)
                .sorted(Comparator.comparing(
                        ControleQualiteDTO::getDateControle,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .toList();
    }

    /** Consulte MS2 sans inventer de résultat quand le service distant échoue. */
    @Override
    public RecolteRemoteDTO consulterRecolteMS2(UUID recolteId) {
        if (recolteId == null) {
            throw new BusinessException("L'identifiant de la récolte est obligatoire.");
        }
        try {
            RecolteRemoteDTO recolte = recolteClient.getRecolteById(recolteId);
            if (recolte == null || recolte.getId() == null) {
                throw new ResourceNotFoundException("Récolte introuvable dans MS2 avec ID : " + recolteId);
            }
            return recolte;
        } catch (FeignException ex) {
            if (ex.status() == 404) {
                throw new ResourceNotFoundException("Récolte introuvable dans MS2 avec ID : " + recolteId);
            }
            if (ex.status() >= 500 || ex.status() == -1) {
                throw new ServiceUnavailableException("Le service MS2 est indisponible. Réessayez plus tard.");
            }
            throw new BusinessException("La consultation de la récolte dans MS2 a échoué.");
        }
    }
}

package tn.agrilink.backend.qualitycertificationservice.services;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.agrilink.backend.qualitycertificationservice.dto.SuiviRecolteQualiteDTO;
import tn.agrilink.backend.qualitycertificationservice.dto.UserRemoteDTO;
import tn.agrilink.backend.qualitycertificationservice.entity.ProcessedEvent;
import tn.agrilink.backend.qualitycertificationservice.entity.SuiviRecolteQualite;
import tn.agrilink.backend.qualitycertificationservice.entity.SuiviRecolteQualite.StatutSuiviQualite;
import tn.agrilink.backend.qualitycertificationservice.event.RecolteEvent;
import tn.agrilink.backend.qualitycertificationservice.exception.ResourceNotFoundException;
import tn.agrilink.backend.qualitycertificationservice.openfeign.UserManagementClient;
import tn.agrilink.backend.qualitycertificationservice.repository.ProcessedEventRepository;
import tn.agrilink.backend.qualitycertificationservice.repository.ControleQualiteRepository;
import tn.agrilink.backend.qualitycertificationservice.repository.SuiviRecolteQualiteRepository;
import tn.agrilink.backend.qualitycertificationservice.enums.StatutControle;
import tn.agrilink.backend.qualitycertificationservice.enums.DecisionQualite;
import tn.agrilink.backend.qualitycertificationservice.enums.TypeControle;
import tn.agrilink.backend.qualitycertificationservice.entity.ControleQualite;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
public class SuiviRecolteQualiteService {

    private final SuiviRecolteQualiteRepository suiviRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final ControleQualiteRepository controleRepository;
    private final UserManagementClient userManagementClient;

    public SuiviRecolteQualiteService(
            SuiviRecolteQualiteRepository suiviRepository,
            ProcessedEventRepository processedEventRepository,
            ControleQualiteRepository controleRepository) {
        this(suiviRepository, processedEventRepository, controleRepository, null);
    }

    @Autowired
    public SuiviRecolteQualiteService(
            SuiviRecolteQualiteRepository suiviRepository,
            ProcessedEventRepository processedEventRepository,
            ControleQualiteRepository controleRepository,
            UserManagementClient userManagementClient) {
        this.suiviRepository = suiviRepository;
        this.processedEventRepository = processedEventRepository;
        this.controleRepository = controleRepository;
        this.userManagementClient = userManagementClient;
    }

    @Transactional
    public boolean enregistrerSuiviDepuisEvenement(RecolteEvent event) {
        if (processedEventRepository.existsByEventId(event.getEventId())) {
            log.warn("[MS6 RabbitMQ] Événement déjà traité (eventId={}), ignoré par idempotence.",
                    event.getEventId());
            return false;
        }

        if (suiviRepository.existsByRecolteId(event.getRecolteId())) {
            ProcessedEvent duplicateMarker = new ProcessedEvent();
            duplicateMarker.setEventId(event.getEventId());
            duplicateMarker.setEventType(event.getEventType());
            duplicateMarker.setRecolteId(event.getRecolteId());
            duplicateMarker.setProcessedAt(LocalDateTime.now());
            processedEventRepository.save(duplicateMarker);

            log.warn("[MS6 RabbitMQ] Un suivi qualité existe déjà pour recolteId={} (eventId={}), ignoré par idempotence.",
                    event.getRecolteId(), event.getEventId());
            return false;
        }

        LocalDateTime now = LocalDateTime.now();

        ProcessedEvent processedEvent = new ProcessedEvent();
        processedEvent.setEventId(event.getEventId());
        processedEvent.setEventType(event.getEventType());
        processedEvent.setRecolteId(event.getRecolteId());
        processedEvent.setProcessedAt(now);
        processedEventRepository.save(processedEvent);

        SuiviRecolteQualite suivi = new SuiviRecolteQualite();
        suivi.setRecolteId(event.getRecolteId());
        suivi.setProductId(event.getProductId());
        suivi.setAgriculteurId(event.getAgriculteurId());
        suivi.setTotalQuantity(event.getTotalQuantity());
        suivi.setHarvestDate(event.getHarvestDate());
        suivi.setStatutSuivi(StatutSuiviQualite.EN_ATTENTE_CONTROLE);
        suivi.setEventId(event.getEventId());
        suivi.setDateDeclarationRecue(now);
        suivi.setObservationsInitiales(
                "Récolte déclarée reçue de MS2 via RabbitMQ - prête pour contrôle qualité."
        );
        suiviRepository.save(suivi);
        // Le contrôle peut avoir été créé avant l'arrivée asynchrone de l'événement.
        recalculerStatut(event.getRecolteId());

        log.info("[MS6 RabbitMQ] Suivi qualité enregistré en H2 pour recolteId={} (productId={}, quantite={}, eventId={})",
                event.getRecolteId(), event.getProductId(), event.getTotalQuantity(), event.getEventId());
        return true;
    }

    /** Synchronise le statut du suivi à partir de tous les contrôles de la récolte. */
    @Transactional
    public void recalculerStatut(UUID recolteId) {
        suiviRepository.findByRecolteId(recolteId).ifPresent(suivi -> {
            suivi.setStatutSuivi(calculerStatut(controleRepository.findByRecolteId(recolteId)));
        });
    }

    private StatutSuiviQualite calculerStatut(List<ControleQualite> controles) {
        TypeControle[] etapes = {
                TypeControle.RECEPTION,
                TypeControle.STOCKAGE,
                TypeControle.AVANT_COMMERCIALISATION,
                TypeControle.EXPEDITION
        };
        StatutSuiviQualite[] attente = {
                StatutSuiviQualite.EN_ATTENTE_RECEPTION,
                StatutSuiviQualite.EN_ATTENTE_STOCKAGE,
                StatutSuiviQualite.EN_ATTENTE_AVANT_COMMERCIALISATION,
                StatutSuiviQualite.EN_ATTENTE_EXPEDITION
        };
        StatutSuiviQualite[] enCours = {
                StatutSuiviQualite.RECEPTION_EN_COURS,
                StatutSuiviQualite.STOCKAGE_EN_COURS,
                StatutSuiviQualite.AVANT_COMMERCIALISATION_EN_COURS,
                StatutSuiviQualite.EXPEDITION_EN_COURS
        };
        StatutSuiviQualite[] nonConforme = {
                StatutSuiviQualite.RECEPTION_NON_CONFORME,
                StatutSuiviQualite.STOCKAGE_NON_CONFORME,
                StatutSuiviQualite.AVANT_COMMERCIALISATION_NON_CONFORME,
                StatutSuiviQualite.EXPEDITION_NON_CONFORME
        };

        for (int index = 0; index < etapes.length; index++) {
            final TypeControle etape = etapes[index];
            boolean validee = controles.stream().anyMatch(c -> c.getTypeControle() == etape
                    && c.getStatut() == StatutControle.TERMINE
                    && c.getDecision() == DecisionQualite.CONFORME);
            if (validee) continue;

            boolean active = controles.stream().anyMatch(c -> c.getTypeControle() == etape
                    && c.getStatut() == StatutControle.EN_COURS);
            if (active) return enCours[index];

            boolean echec = controles.stream().anyMatch(c -> c.getTypeControle() == etape
                    && c.getStatut() == StatutControle.TERMINE
                    && c.getDecision() == DecisionQualite.NON_CONFORME);
            return echec ? nonConforme[index] : attente[index];
        }
        return StatutSuiviQualite.QUALITE_VALIDEE;
    }

    @Transactional(readOnly = true)
    public List<SuiviRecolteQualiteDTO> listerTousLesSuivis() {
        Map<UUID, Optional<UserRemoteDTO>> cacheProducteurs = new HashMap<>();
        return suiviRepository.findAllByOrderByDateDeclarationRecueDesc()
                .stream()
                .map(entity -> toDTO(entity, cacheProducteurs))
                .toList();
    }

    @Transactional(readOnly = true)
    public Set<UUID> listerProduitsControles() {
        return suiviRepository.findAll()
                .stream()
                .filter(s -> s.getStatutSuivi() != StatutSuiviQualite.EN_ATTENTE_CONTROLE
                        && s.getStatutSuivi() != StatutSuiviQualite.EN_ATTENTE_RECEPTION)
                .map(SuiviRecolteQualite::getProductId)
                .collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public Set<String> listerOffresControlees() {
        return suiviRepository.findAll()
                .stream()
                .filter(s -> s.getStatutSuivi() != StatutSuiviQualite.EN_ATTENTE_CONTROLE
                        && s.getStatutSuivi() != StatutSuiviQualite.EN_ATTENTE_RECEPTION)
                .filter(s -> s.getProductId() != null && s.getAgriculteurId() != null)
                .map(s -> s.getProductId() + "|" + s.getAgriculteurId())
                .collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public SuiviRecolteQualiteDTO consulterParRecolteId(UUID recolteId) {
        SuiviRecolteQualite suivi = suiviRepository.findByRecolteId(recolteId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Aucun suivi qualité préparé pour la récolte avec ID : " + recolteId
                ));
        return toDTO(suivi, new HashMap<>());
    }

    private SuiviRecolteQualiteDTO toDTO(
            SuiviRecolteQualite entity,
            Map<UUID, Optional<UserRemoteDTO>> cacheProducteurs) {
        UserRemoteDTO producteur = resolveProducteur(entity.getAgriculteurId(), cacheProducteurs).orElse(null);
        return new SuiviRecolteQualiteDTO(
                entity.getIdSuivi(),
                entity.getRecolteId(),
                entity.getProductId(),
                entity.getAgriculteurId(),
                entity.getTotalQuantity(),
                entity.getHarvestDate(),
                entity.getStatutSuivi(),
                entity.getEventId(),
                entity.getDateDeclarationRecue(),
                entity.getObservationsInitiales(),
                producteur != null ? producteur.getFirstName() : null,
                producteur != null ? producteur.getLastName() : null,
                producteur != null ? producteur.getPhone() : null,
                producteur != null ? producteur.getAddress() : null,
                producteur != null ? producteur.getStatus() : null
        );
    }

    private Optional<UserRemoteDTO> resolveProducteur(
            UUID agriculteurId,
            Map<UUID, Optional<UserRemoteDTO>> cache) {
        if (agriculteurId == null || userManagementClient == null) {
            return Optional.empty();
        }
        return cache.computeIfAbsent(agriculteurId, id -> {
            try {
                return Optional.ofNullable(userManagementClient.getUserByKeycloakId(id.toString()));
            } catch (FeignException ex) {
                log.warn("Profil du producteur {} non disponible dans MS1 (HTTP {}).", id, ex.status());
                return Optional.empty();
            } catch (RuntimeException ex) {
                log.warn("Erreur lors de la récupération du producteur {} : {}", id, ex.getMessage());
                return Optional.empty();
            }
        });
    }
}

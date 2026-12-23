package tn.agrilink.backend.qualitycertificationservice.services;

import lombok.AllArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.agrilink.backend.qualitycertificationservice.dto.SuiviRecolteQualiteDTO;
import tn.agrilink.backend.qualitycertificationservice.entity.ProcessedEvent;
import tn.agrilink.backend.qualitycertificationservice.entity.SuiviRecolteQualite;
import tn.agrilink.backend.qualitycertificationservice.entity.SuiviRecolteQualite.StatutSuiviQualite;
import tn.agrilink.backend.qualitycertificationservice.event.RecolteEvent;
import tn.agrilink.backend.qualitycertificationservice.exception.ResourceNotFoundException;
import tn.agrilink.backend.qualitycertificationservice.repository.ProcessedEventRepository;
import tn.agrilink.backend.qualitycertificationservice.repository.ControleQualiteRepository;
import tn.agrilink.backend.qualitycertificationservice.repository.SuiviRecolteQualiteRepository;
import tn.agrilink.backend.qualitycertificationservice.enums.StatutControle;
import tn.agrilink.backend.qualitycertificationservice.enums.DecisionQualite;
import tn.agrilink.backend.qualitycertificationservice.enums.TypeControle;
import tn.agrilink.backend.qualitycertificationservice.entity.ControleQualite;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@AllArgsConstructor
public class SuiviRecolteQualiteService {

    private static final Logger log = LoggerFactory.getLogger(SuiviRecolteQualiteService.class);

    private final SuiviRecolteQualiteRepository suiviRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final ControleQualiteRepository controleRepository;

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
        return suiviRepository.findAllByOrderByDateDeclarationRecueDesc()
                .stream()
                .map(this::toDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public SuiviRecolteQualiteDTO consulterParRecolteId(UUID recolteId) {
        SuiviRecolteQualite suivi = suiviRepository.findByRecolteId(recolteId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Aucun suivi qualité préparé pour la récolte avec ID : " + recolteId
                ));
        return toDTO(suivi);
    }

    private SuiviRecolteQualiteDTO toDTO(SuiviRecolteQualite entity) {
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
                entity.getObservationsInitiales()
        );
    }
}

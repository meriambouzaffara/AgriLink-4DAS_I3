package com.agrilink.agriculturalmanagementservice.service.impl;

import com.agrilink.agriculturalmanagementservice.dto.RecolteCreationDTO;
import com.agrilink.agriculturalmanagementservice.dto.RecolteReponseDTO;
import com.agrilink.agriculturalmanagementservice.dto.ReservationQuantiteRequest;
import com.agrilink.agriculturalmanagementservice.dto.ReservationQuantiteResponse;
import com.agrilink.agriculturalmanagementservice.dto.event.QuantiteRecolteRecueEvent;
import com.agrilink.agriculturalmanagementservice.entity.Produit;
import com.agrilink.agriculturalmanagementservice.entity.Recolte;
import com.agrilink.agriculturalmanagementservice.entity.ReservationRecolte;
import com.agrilink.agriculturalmanagementservice.entity.ReceptionRecolteEvent;
import com.agrilink.agriculturalmanagementservice.enums.StatutRecolte;
import com.agrilink.agriculturalmanagementservice.exception.DonneesInvalidesException;
import com.agrilink.agriculturalmanagementservice.exception.ConflitMetierException;
import com.agrilink.agriculturalmanagementservice.exception.RessourceIntrouvableException;
import com.agrilink.agriculturalmanagementservice.mapper.RecolteMapper;
import com.agrilink.agriculturalmanagementservice.producer.RecolteOutboxService;
import com.agrilink.agriculturalmanagementservice.repository.ProduitRepository;
import com.agrilink.agriculturalmanagementservice.repository.RecolteRepository;
import com.agrilink.agriculturalmanagementservice.repository.ReservationRecolteRepository;
import com.agrilink.agriculturalmanagementservice.repository.ReceptionRecolteEventRepository;
import com.agrilink.agriculturalmanagementservice.securite.SecuriteService;
import com.agrilink.agriculturalmanagementservice.service.RecolteService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.math.BigDecimal;

@Service
@Transactional
public class RecolteServiceImpl implements RecolteService {

    private final RecolteRepository recolteRepository;
    private final ProduitRepository produitRepository;
    private final RecolteMapper recolteMapper;
    private final SecuriteService securiteService;
    private final ReservationRecolteRepository reservationRepository;
    private final ReceptionRecolteEventRepository receptionEventRepository;
    private final RecolteOutboxService recolteOutboxService;

    public RecolteServiceImpl(RecolteRepository recolteRepository,
                              ProduitRepository produitRepository,
                              RecolteMapper recolteMapper,
                              SecuriteService securiteService,
                              ReservationRecolteRepository reservationRepository,
                              ReceptionRecolteEventRepository receptionEventRepository,
                              RecolteOutboxService recolteOutboxService) {
        this.recolteRepository = recolteRepository;
        this.produitRepository = produitRepository;
        this.recolteMapper = recolteMapper;
        this.securiteService = securiteService;
        this.reservationRepository = reservationRepository;
        this.receptionEventRepository = receptionEventRepository;
        this.recolteOutboxService = recolteOutboxService;
    }

    @Override
    public RecolteReponseDTO declarerRecolte(RecolteCreationDTO dto) {
        if (dto.produitId() == null) {
            throw new DonneesInvalidesException("L'identifiant du produit est obligatoire");
        }
        if (dto.agriculteurId() == null) {
            throw new DonneesInvalidesException("L'identifiant de l'agriculteur est obligatoire");
        }
        if (dto.quantiteTotale() == null || dto.quantiteTotale() <= 0) {
            throw new DonneesInvalidesException("La quantité totale doit être strictement positive");
        }
        if (dto.dateRecolte() == null) {
            throw new DonneesInvalidesException("La date de récolte est obligatoire");
        }
        if (dto.dateDisponibilite() == null) {
            throw new DonneesInvalidesException("La date de disponibilité est obligatoire");
        }
        if (dto.dateDisponibilite().isBefore(dto.dateRecolte())) {
            throw new DonneesInvalidesException("La date de disponibilité doit être supérieure ou égale à la date de récolte");
        }

        // Vérification de sécurité : l'agriculteur connecté ne peut déclarer une récolte que pour lui-même
        securiteService.validerAccesAgriculteur(dto.agriculteurId());

        Produit produit = produitRepository.findById(dto.produitId())
                .orElseThrow(() -> new RessourceIntrouvableException("Produit introuvable avec l'identifiant : " + dto.produitId()));

        Recolte recolte = recolteMapper.toEntity(dto, produit);
        // Règles métier : à la création, quantité disponible = quantité totale et statut = DISPONIBLE
        recolte.setQuantiteDisponible(dto.quantiteTotale());
        recolte.setStatut(StatutRecolte.DISPONIBLE);

        Recolte enregistree = recolteRepository.save(recolte);
        // Publie l'événement RecolteDeclared de manière fiable (pattern Outbox) vers MS6 via RabbitMQ
        recolteOutboxService.enregistrerEvenementRecolteDeclared(enregistree);
        return recolteMapper.toDto(enregistree);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecolteReponseDTO> consulterToutesLesRecoltes() {
        return recolteRepository.findAll()
                .stream()
                .map(recolteMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public RecolteReponseDTO consulterRecolteParId(UUID id) {
        return recolteRepository.findById(id)
                .map(recolteMapper::toDto)
                .orElseThrow(() -> new RessourceIntrouvableException("Récolte introuvable avec l'identifiant : " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecolteReponseDTO> consulterRecoltesParAgriculteur(UUID agriculteurId) {
        return recolteRepository.findByAgriculteurId(agriculteurId)
                .stream()
                .map(recolteMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecolteReponseDTO> consulterRecoltesParProduit(UUID produitId) {
        return recolteRepository.findByProduitId(produitId)
                .stream()
                .map(recolteMapper::toDto)
                .toList();
    }

    @Override
    public RecolteReponseDTO modifierRecolte(UUID id, RecolteCreationDTO dto) {
        Recolte recolte = recolteRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Récolte introuvable avec l'identifiant : " + id));

        // Vérification de sécurité : seul le propriétaire peut modifier sa récolte
        securiteService.validerAccesAgriculteur(recolte.getAgriculteurId());

        if (dto.quantiteTotale() == null || dto.quantiteTotale() <= 0) {
            throw new DonneesInvalidesException("La quantité totale doit être strictement positive");
        }
        if (dto.dateDisponibilite() != null && dto.dateRecolte() != null && dto.dateDisponibilite().isBefore(dto.dateRecolte())) {
            throw new DonneesInvalidesException("La date de disponibilité doit être supérieure ou égale à la date de récolte");
        }

        Produit produit = null;
        if (dto.produitId() != null) {
            produit = produitRepository.findById(dto.produitId())
                    .orElseThrow(() -> new RessourceIntrouvableException("Produit introuvable avec l'identifiant : " + dto.produitId()));
        }

        // Vérifier la cohérence de la quantité disponible par rapport à la nouvelle quantité totale
        double differenceQuantite = dto.quantiteTotale() - recolte.getQuantiteTotale();
        double nouvelleQuantiteDisponible = recolte.getQuantiteDisponible() + differenceQuantite;

        if (nouvelleQuantiteDisponible < 0) {
            throw new DonneesInvalidesException("La nouvelle quantité totale ne peut pas être inférieure aux quantités déjà engagées");
        }
        if (nouvelleQuantiteDisponible > dto.quantiteTotale()) {
            nouvelleQuantiteDisponible = dto.quantiteTotale();
        }

        recolte.setQuantiteTotale(dto.quantiteTotale());
        recolte.setQuantiteDisponible(nouvelleQuantiteDisponible);
        recolteMapper.updateEntityFromDto(recolte, dto, produit);

        Recolte misAJour = recolteRepository.save(recolte);
        return recolteMapper.toDto(misAJour);
    }

    @Override
    public RecolteReponseDTO modifierStatutRecolte(UUID id, StatutRecolte statut) {
        if (statut == null) {
            throw new DonneesInvalidesException("Le statut de la récolte est obligatoire");
        }

        Recolte recolte = recolteRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Récolte introuvable avec l'identifiant : " + id));

        // Vérification de sécurité : seul le propriétaire peut modifier le statut de sa récolte
        securiteService.validerAccesAgriculteur(recolte.getAgriculteurId());

        recolte.setStatut(statut);
        if (statut == StatutRecolte.INDISPONIBLE || statut == StatutRecolte.ENDOMMAGEE) {
            recolte.setQuantiteDisponible(0.0);
        }

        Recolte misAJour = recolteRepository.save(recolte);
        return recolteMapper.toDto(misAJour);
    }

    @Override
    public ReservationQuantiteResponse reserverQuantite(UUID id, ReservationQuantiteRequest request) {
        if (request.quantite() == null || request.quantite().compareTo(BigDecimal.ZERO) <= 0
                || request.propositionId() == null || request.annonceId() == null) {
            throw new DonneesInvalidesException("La quantite et les identifiants de proposition et d'annonce sont obligatoires.");
        }

        Recolte recolte = recolteRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Recolte introuvable avec l'identifiant : " + id));

        ReservationRecolte reservation = reservationRepository.findById(request.propositionId()).orElse(null);
        if (reservation != null && (!reservation.getRecolteId().equals(id)
                || !reservation.getAnnonceId().equals(request.annonceId()))) {
            throw new ConflitMetierException("Cette proposition est deja associee a une autre reservation.");
        }

        BigDecimal ancienneQuantite = reservation == null ? BigDecimal.ZERO : reservation.getQuantite();
        BigDecimal variation = request.quantite().subtract(ancienneQuantite);
        BigDecimal disponible = BigDecimal.valueOf(recolte.getQuantiteDisponible());

        if (variation.signum() > 0) {
            if (recolte.getStatut() != StatutRecolte.DISPONIBLE
                    && recolte.getStatut() != StatutRecolte.PARTIELLEMENT_DISPONIBLE) {
                throw new ConflitMetierException("La recolte n'est plus disponible.");
            }
            if (disponible.compareTo(variation) < 0) {
                throw new ConflitMetierException("Quantite disponible insuffisante.");
            }
        }

        BigDecimal nouveauDisponible = disponible.subtract(variation);
        if (nouveauDisponible.signum() < 0) {
            throw new ConflitMetierException("Quantite disponible insuffisante.");
        }
        recolte.setQuantiteDisponible(nouveauDisponible.doubleValue());
        recolte.setStatut(nouveauDisponible.signum() == 0
                ? StatutRecolte.INDISPONIBLE
                : nouveauDisponible.compareTo(BigDecimal.valueOf(recolte.getQuantiteTotale())) < 0
                ? StatutRecolte.PARTIELLEMENT_DISPONIBLE
                : StatutRecolte.DISPONIBLE);

        if (reservation == null) {
            reservation = new ReservationRecolte(request.propositionId(), request.annonceId(), id, request.quantite());
        } else {
            reservation.setQuantite(request.quantite());
        }
        reservationRepository.save(reservation);
        recolteRepository.save(recolte);

        return new ReservationQuantiteResponse(true, id, recolte.getQuantiteDisponible(), "Quantite reservee.");
    }

    @Override
    public void enregistrerQuantiteRecue(QuantiteRecolteRecueEvent event) {
        if (event.evenementId() == null || event.recolteId() == null || event.quantiteRecue() == null
                || event.quantiteRecue().signum() <= 0) {
            throw new DonneesInvalidesException("Evenement de reception incomplet ou invalide.");
        }
        if (receptionEventRepository.existsById(event.evenementId())) {
            return;
        }
        Recolte recolte = recolteRepository.findByIdForUpdate(event.recolteId())
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "Recolte introuvable avec l'identifiant : " + event.recolteId()));
        BigDecimal dejaRecue = BigDecimal.valueOf(recolte.getQuantiteRecue());
        BigDecimal nouvelleQuantiteRecue = dejaRecue.add(event.quantiteRecue());
        if (nouvelleQuantiteRecue.compareTo(BigDecimal.valueOf(recolte.getQuantiteTotale())) > 0) {
            throw new ConflitMetierException("La quantite recue depasse la quantite totale de la recolte.");
        }

        recolte.setQuantiteRecue(nouvelleQuantiteRecue.doubleValue());
        recolteRepository.save(recolte);
        receptionEventRepository.save(new ReceptionRecolteEvent(
                event.evenementId(), event.recolteId(), event.quantiteRecue()));
    }
}

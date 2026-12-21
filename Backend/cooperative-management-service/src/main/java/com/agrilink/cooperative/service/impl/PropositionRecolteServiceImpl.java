package com.agrilink.cooperative.service.impl;

import com.agrilink.cooperative.dto.PropositionRecolteRequest;
import com.agrilink.cooperative.dto.PropositionRecolteResponse;
import com.agrilink.cooperative.dto.ReceptionRecolteRequest;
import com.agrilink.cooperative.dto.TraiterPropositionRequest;
import com.agrilink.cooperative.dto.external.ReservationQuantiteRequest;
import com.agrilink.cooperative.dto.external.UserRemoteDto;
import com.agrilink.cooperative.entity.*;
import com.agrilink.cooperative.exception.BusinessException;
import com.agrilink.cooperative.exception.ForbiddenException;
import com.agrilink.cooperative.exception.ResourceNotFoundException;
import com.agrilink.cooperative.mapper.PropositionRecolteMapper;
import com.agrilink.cooperative.openfeign.AgriculturalManagementClient;
import com.agrilink.cooperative.producer.CooperativeEventProducer;
import com.agrilink.cooperative.repository.AnnonceCollecteRepository;
import com.agrilink.cooperative.repository.BesoinClientRepository;
import com.agrilink.cooperative.repository.PropositionRecolteRepository;
import com.agrilink.cooperative.service.PropositionRecolteService;
import com.agrilink.cooperative.service.UserVerificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class PropositionRecolteServiceImpl implements PropositionRecolteService {

    private final PropositionRecolteRepository propositionRecolteRepository;
    private final AnnonceCollecteRepository annonceCollecteRepository;
    private final BesoinClientRepository besoinClientRepository;
    private final PropositionRecolteMapper mapper;
    private final AgriculturalManagementClient agriculturalManagementClient;
    private final CooperativeEventProducer cooperativeEventProducer;
    private final UserVerificationService userVerificationService;

    @Override
    public PropositionRecolteResponse createProposition(Long annonceId, PropositionRecolteRequest request) {
        UserRemoteDto currentFarmer = userVerificationService.getVerifiedActiveUser("AGRICULTEUR");
        AnnonceCollecte annonce = annonceCollecteRepository.findById(annonceId)
                .orElseThrow(() -> new ResourceNotFoundException("Annonce de collecte introuvable avec l'identifiant: " + annonceId));

        if (request.getAnnonceId() != null && !request.getAnnonceId().equals(annonceId)) {
            throw new BusinessException("L'identifiant de l'annonce dans le corps ne correspond pas à l'URL.");
        }

        if (annonce.getStatut() != StatutAnnonce.OUVERTE) {
            throw new BusinessException("Impossible de soumettre une proposition sur une annonce non ouverte (Statut: " + annonce.getStatut() + ").");
        }

        // Verification synchrone MS2 : recolte existante et quantite disponible.
        var recolte = agriculturalManagementClient.getRecolteById(request.getRecolteId());
        if (recolte.agriculteurId() == null
                || currentFarmer.keycloakId() == null
                || !currentFarmer.keycloakId().equalsIgnoreCase(recolte.agriculteurId().toString())) {
            throw new ForbiddenException("La recolte n'appartient pas a l'agriculteur authentifie.");
        }
        if (recolte.statut() != null
                && !"DISPONIBLE".equalsIgnoreCase(recolte.statut())
                && !"PARTIELLEMENT_DISPONIBLE".equalsIgnoreCase(recolte.statut())) {
            throw new BusinessException("La recolte n'est pas disponible.");
        }
        if (recolte.quantiteDisponible() == null
                || BigDecimal.valueOf(recolte.quantiteDisponible()).compareTo(request.getQuantiteProposee()) < 0) {
            throw new BusinessException("Quantite disponible insuffisante sur la recolte.");
        }
        if (annonce.getBesoin() != null
                && !annonce.getBesoin().getProductId().equals(recolte.produitId())) {
            throw new BusinessException("La recolte ne correspond pas au produit demande dans l'annonce.");
        }

        request.setAgriculteurId(currentFarmer.id());
        PropositionRecolte proposition = mapper.toEntity(request, annonce);
        PropositionRecolte saved = propositionRecolteRepository.save(proposition);
        return mapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PropositionRecolteResponse> getAllPropositions(Long annonceId, Long agriculteurId, StatutProposition statut) {
        UserRemoteDto currentUser = userVerificationService.getVerifiedActiveUser();
        Long responsableId = null;
        if ("AGRICULTEUR".equalsIgnoreCase(currentUser.userRole())) {
            agriculteurId = currentUser.id();
        } else if ("RESPONSABLE_COOPERATIVE".equalsIgnoreCase(currentUser.userRole())) {
            responsableId = currentUser.id();
        } else if (!"ADMIN".equalsIgnoreCase(currentUser.userRole())) {
            throw new ForbiddenException("Role non autorise a consulter les propositions.");
        }
        if (annonceId != null && !annonceCollecteRepository.existsById(annonceId)) {
            throw new ResourceNotFoundException("Annonce de collecte introuvable avec l'identifiant: " + annonceId);
        }
        return propositionRecolteRepository.search(annonceId, agriculteurId, responsableId, statut).stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PropositionRecolteResponse getPropositionById(Long id) {
        PropositionRecolte proposition = findById(id);
        requireCanAccess(proposition, userVerificationService.getVerifiedActiveUser());
        return mapper.toResponse(proposition);
    }

    @Override
    public PropositionRecolteResponse traiterDecision(Long id, TraiterPropositionRequest request) {
        UserRemoteDto currentResponsible =
                userVerificationService.getVerifiedActiveUser("RESPONSABLE_COOPERATIVE");
        PropositionRecolte proposition = findById(id);
        requireResponsibleOwner(proposition, currentResponsible.id());

        if (proposition.getStatut() == StatutProposition.RECUE || proposition.getStatut() == StatutProposition.RECUE_PARTIELLEMENT) {
            throw new BusinessException("Impossible de modifier la décision sur une proposition déjà reçue.");
        }

        StatutProposition nouveauStatut = request.getStatut();

        if (nouveauStatut == StatutProposition.ACCEPTEE || nouveauStatut == StatutProposition.ACCEPTEE_PARTIELLEMENT) {
            BigDecimal qteAcceptee = request.getQuantiteAcceptee();
            if (qteAcceptee == null || qteAcceptee.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException("La quantité acceptée doit être supérieure à zéro.");
            }
            if (qteAcceptee.compareTo(proposition.getQuantiteProposee()) > 0) {
                throw new BusinessException("La quantité acceptée ne peut pas dépasser la quantité proposée (" + proposition.getQuantiteProposee() + ").");
            }
            // Reservation synchrone obligatoire aupres de MS2 avant toute acceptation (sinon 503 et rollback)
            var reservation = agriculturalManagementClient.reserverQuantite(
                    proposition.getRecolteId(),
                    new ReservationQuantiteRequest(qteAcceptee, proposition.getId(), proposition.getAnnonceId()));
            if (reservation == null || !reservation.reservee()) {
                throw new BusinessException(reservation != null && reservation.message() != null
                        ? reservation.message()
                        : "La reservation sur MS2 a ete refusee.");
            }
            proposition.setQuantiteAcceptee(qteAcceptee);
            proposition.setStatut(nouveauStatut);
        } else if (nouveauStatut == StatutProposition.REFUSEE) {
            proposition.setQuantiteAcceptee(BigDecimal.ZERO);
            proposition.setStatut(StatutProposition.REFUSEE);
        } else {
            throw new BusinessException("Statut de décision non valide: " + nouveauStatut);
        }

        PropositionRecolte saved = propositionRecolteRepository.save(proposition);

        // Recalcul de la quantité acceptée totale pour l'annonce
        AnnonceCollecte annonce = proposition.getAnnonce();
        recalculerQuantiteAccepteeAnnonce(annonce);

        return mapper.toResponse(saved);
    }

    @Override
    public PropositionRecolteResponse enregistrerReception(Long id, ReceptionRecolteRequest request) {
        UserRemoteDto currentResponsible =
                userVerificationService.getVerifiedActiveUser("RESPONSABLE_COOPERATIVE");
        PropositionRecolte proposition = findById(id);
        requireResponsibleOwner(proposition, currentResponsible.id());

        if (proposition.getStatut() == StatutProposition.RECUE) {
            throw new BusinessException("Une réception complète a déjà été enregistrée pour cette proposition.");
        }
        if (proposition.getStatut() != StatutProposition.ACCEPTEE
                && proposition.getStatut() != StatutProposition.ACCEPTEE_PARTIELLEMENT
                && proposition.getStatut() != StatutProposition.RECUE_PARTIELLEMENT) {
            throw new BusinessException("Seules les propositions acceptées peuvent faire l'objet d'une réception au dépôt.");
        }

        BigDecimal qteRecue = request.getQuantiteRecue();
        if (qteRecue == null || qteRecue.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("La quantité reçue doit être supérieure à zéro.");
        }
        if (qteRecue.compareTo(proposition.getQuantiteAcceptee()) > 0) {
            throw new BusinessException("La quantité reçue ne peut pas dépasser la quantité acceptée.");
        }

        BigDecimal dejaRecue = proposition.getQuantiteRecue() != null
                ? proposition.getQuantiteRecue()
                : BigDecimal.ZERO;
        BigDecimal quantiteRecueDelta = qteRecue;
        BigDecimal nouvelleQuantiteRecue = dejaRecue.add(qteRecue);
        if (nouvelleQuantiteRecue.compareTo(proposition.getQuantiteAcceptee()) > 0) {
            throw new BusinessException("Le cumul des quantités reçues dépasse la quantité acceptée.");
        }

        proposition.setQuantiteRecue(nouvelleQuantiteRecue);
        proposition.setDateReception(LocalDateTime.now());

        if (nouvelleQuantiteRecue.compareTo(proposition.getQuantiteAcceptee()) >= 0) {
            proposition.setStatut(StatutProposition.RECUE);
        } else {
            proposition.setStatut(StatutProposition.RECUE_PARTIELLEMENT);
        }

        PropositionRecolte saved = propositionRecolteRepository.save(proposition);

        // =========================================================================
        // APPLICATION STRICTE DE LA RÈGLE MÉTIER (Cahier des charges) :
        // "Un besoin est considéré comme satisfait uniquement lorsque la quantité
        // réellement reçue couvre la quantité demandée, et non sur la base des
        // seules quantités acceptées."
        // =========================================================================
        AnnonceCollecte annonce = proposition.getAnnonce();
        if (annonce != null && annonce.getBesoin() != null) {
            BesoinClient besoin = annonce.getBesoin();

            List<PropositionRecolte> toutesPropositions = propositionRecolteRepository.findByAnnonce_Id(annonce.getId());
            BigDecimal sommeQuantiteRecue = toutesPropositions.stream()
                    .map(p -> p.getQuantiteRecue() != null ? p.getQuantiteRecue() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            if (besoin.estCouvertParQuantiteRecue(sommeQuantiteRecue)) {
                besoin.setStatut(StatutBesoin.SATISFAIT);
                besoinClientRepository.save(besoin);
            }
        }

        // Publication asynchrone de l'evenement QuantiteRecolteRecue dans RabbitMQ.
        cooperativeEventProducer.publierQuantiteRecolteRecue(
                saved.getRecolteId(), quantiteRecueDelta);

        return mapper.toResponse(saved);
    }

    @Override
    public void deleteProposition(Long id) {
        PropositionRecolte entity = findById(id);
        requireCanAccess(entity, userVerificationService.getVerifiedActiveUser());
        if (entity.getStatut() == StatutProposition.RECUE || entity.getStatut() == StatutProposition.RECUE_PARTIELLEMENT) {
            throw new BusinessException("Impossible de supprimer une proposition déjà reçue.");
        }
        AnnonceCollecte annonce = entity.getAnnonce();
        propositionRecolteRepository.delete(entity);
        propositionRecolteRepository.flush();
        recalculerQuantiteAccepteeAnnonce(annonce);
    }

    private PropositionRecolte findById(Long id) {
        return propositionRecolteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Proposition de récolte introuvable avec l'identifiant: " + id));
    }

    private void requireCanAccess(PropositionRecolte proposition, UserRemoteDto user) {
        if ("ADMIN".equalsIgnoreCase(user.userRole())
                || ("AGRICULTEUR".equalsIgnoreCase(user.userRole())
                && user.id().equals(proposition.getAgriculteurId()))
                || ("RESPONSABLE_COOPERATIVE".equalsIgnoreCase(user.userRole())
                && user.id().equals(proposition.getAnnonce().getResponsableId()))) {
            return;
        }
        throw new ForbiddenException("Cette proposition n'est pas accessible a l'utilisateur authentifie.");
    }

    private void requireResponsibleOwner(PropositionRecolte proposition, Long responsableId) {
        if (!responsableId.equals(proposition.getAnnonce().getResponsableId())) {
            throw new ForbiddenException("Cette proposition n'appartient pas au responsable authentifie.");
        }
    }

    private void recalculerQuantiteAccepteeAnnonce(AnnonceCollecte annonce) {
        if (annonce == null) return;
        List<PropositionRecolte> propositions = propositionRecolteRepository.findByAnnonce_Id(annonce.getId());
        BigDecimal totalAcceptee = propositions.stream()
                .filter(p -> p.getStatut() == StatutProposition.ACCEPTEE
                        || p.getStatut() == StatutProposition.ACCEPTEE_PARTIELLEMENT
                        || p.getStatut() == StatutProposition.RECUE
                        || p.getStatut() == StatutProposition.RECUE_PARTIELLEMENT)
                .map(p -> p.getQuantiteAcceptee() != null ? p.getQuantiteAcceptee() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        annonce.setQuantiteAcceptee(totalAcceptee);
        if (totalAcceptee.compareTo(annonce.getQuantiteObjectif()) >= 0 && annonce.getStatut() == StatutAnnonce.OUVERTE) {
            annonce.setStatut(StatutAnnonce.OBJECTIF_ATTEINT);
        } else if (totalAcceptee.compareTo(annonce.getQuantiteObjectif()) < 0 && annonce.getStatut() == StatutAnnonce.OBJECTIF_ATTEINT) {
            annonce.setStatut(StatutAnnonce.OUVERTE);
        }
        annonceCollecteRepository.save(annonce);
    }
}

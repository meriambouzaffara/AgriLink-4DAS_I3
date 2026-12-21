package com.agrilink.cooperative.service.impl;

import com.agrilink.cooperative.dto.BesoinClientRequest;
import com.agrilink.cooperative.dto.BesoinClientResponse;
import com.agrilink.cooperative.entity.BesoinClient;
import com.agrilink.cooperative.entity.StatutBesoin;
import com.agrilink.cooperative.exception.BusinessException;
import com.agrilink.cooperative.exception.ForbiddenException;
import com.agrilink.cooperative.exception.ResourceNotFoundException;
import com.agrilink.cooperative.mapper.BesoinClientMapper;
import com.agrilink.cooperative.openfeign.AgriculturalManagementClient;
import com.agrilink.cooperative.repository.BesoinClientRepository;
import com.agrilink.cooperative.service.BesoinClientService;
import com.agrilink.cooperative.service.UserVerificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class BesoinClientServiceImpl implements BesoinClientService {

    private final BesoinClientRepository besoinClientRepository;
    private final BesoinClientMapper mapper;
    private final AgriculturalManagementClient agriculturalManagementClient;
    private final UserVerificationService userVerificationService;

    @Override
    public BesoinClientResponse createBesoin(BesoinClientRequest request) {
        request.setClientId(userVerificationService.getVerifiedActiveUser("CLIENT").id());

        // Vérification du produit via MS2 (non bloquante : si MS2 est indisponible, on continue)
        try {
            agriculturalManagementClient.getProduitById(request.getProductId());
        } catch (Exception e) {
            log.warn("Verification MS2 produit {} impossible ({}), besoin enregistré quand même.",
                    request.getProductId(), e.getMessage());
        }

        BesoinClient entity = mapper.toEntity(request);
        BesoinClient saved = besoinClientRepository.save(entity);
        return mapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BesoinClientResponse> getAllBesoins(Long clientId, UUID productId, StatutBesoin statut) {
        var currentUser = userVerificationService.getVerifiedActiveUser();
        if ("CLIENT".equalsIgnoreCase(currentUser.userRole())) {
            clientId = currentUser.id();
        } else if (!"RESPONSABLE_COOPERATIVE".equalsIgnoreCase(currentUser.userRole())
                && !"ADMIN".equalsIgnoreCase(currentUser.userRole())) {
            throw new ForbiddenException("Role non autorise a consulter les besoins.");
        }
        return besoinClientRepository.search(clientId, productId, statut).stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BesoinClientResponse getBesoinById(Long id) {
        var currentUser = userVerificationService.getVerifiedActiveUser();
        BesoinClient entity = findById(id);
        if ("CLIENT".equalsIgnoreCase(currentUser.userRole())) {
            requireOwner(entity, currentUser.id());
        } else if (!"RESPONSABLE_COOPERATIVE".equalsIgnoreCase(currentUser.userRole())
                && !"ADMIN".equalsIgnoreCase(currentUser.userRole())) {
            throw new ForbiddenException("Role non autorise a consulter les besoins.");
        }
        return mapper.toResponse(entity);
    }

    @Override
    public BesoinClientResponse updateBesoin(Long id, BesoinClientRequest request) {
        BesoinClient entity = findOwnedByCurrentClient(id);
        if (entity.getStatut() == StatutBesoin.SATISFAIT || entity.getStatut() == StatutBesoin.ANNULE) {
            throw new BusinessException("Impossible de modifier un besoin déjà " + entity.getStatut());
        }
        request.setClientId(entity.getClientId());
        mapper.updateEntityFromRequest(entity, request);
        return mapper.toResponse(besoinClientRepository.save(entity));
    }

    @Override
    public void deleteBesoin(Long id) {
        BesoinClient entity = findOwnedByCurrentClient(id);
        if (entity.getAnnonceCollecte() != null) {
            throw new BusinessException("Impossible de supprimer un besoin déjà pris en charge par une annonce de collecte.");
        }
        besoinClientRepository.delete(entity);
    }

    @Override
    public BesoinClientResponse annulerBesoin(Long id) {
        BesoinClient entity = findOwnedByCurrentClient(id);
        if (entity.getStatut() == StatutBesoin.SATISFAIT) {
            throw new BusinessException("Impossible d'annuler un besoin déjà satisfait.");
        }
        entity.setStatut(StatutBesoin.ANNULE);
        return mapper.toResponse(besoinClientRepository.save(entity));
    }

    private BesoinClient findById(Long id) {
        return besoinClientRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Besoin client introuvable avec l'identifiant: " + id));
    }

    private BesoinClient findOwnedByCurrentClient(Long id) {
        Long currentClientId = userVerificationService.getVerifiedActiveUser("CLIENT").id();
        BesoinClient besoin = findById(id);
        requireOwner(besoin, currentClientId);
        return besoin;
    }

    private void requireOwner(BesoinClient besoin, Long currentClientId) {
        if (!currentClientId.equals(besoin.getClientId())) {
            throw new ForbiddenException("Ce besoin n'appartient pas au client authentifie.");
        }
    }
}

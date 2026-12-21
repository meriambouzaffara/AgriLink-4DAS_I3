package com.agrilink.cooperative.controller;

import com.agrilink.cooperative.dto.PropositionRecolteRequest;
import com.agrilink.cooperative.dto.PropositionRecolteResponse;
import com.agrilink.cooperative.dto.ReceptionRecolteRequest;
import com.agrilink.cooperative.dto.TraiterPropositionRequest;
import com.agrilink.cooperative.entity.StatutProposition;
import com.agrilink.cooperative.service.PropositionRecolteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/ms5/propositions")
@RequiredArgsConstructor
public class PropositionRecolteController {

    private final PropositionRecolteService propositionRecolteService;

    @PostMapping("/annonce/{annonceId}")
    @PreAuthorize("hasAnyRole('ADMIN','AGRICULTEUR')")
    public ResponseEntity<PropositionRecolteResponse> createProposition(
            @PathVariable Long annonceId,
            @Valid @RequestBody PropositionRecolteRequest request) {
        PropositionRecolteResponse created = propositionRecolteService.createProposition(annonceId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/ms5/propositions/{id}").buildAndExpand(created.getId()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    public List<PropositionRecolteResponse> getAllPropositions(
            @RequestParam(required = false) Long annonceId,
            @RequestParam(required = false) Long agriculteurId,
            @RequestParam(required = false) StatutProposition statut) {
        return propositionRecolteService.getAllPropositions(annonceId, agriculteurId, statut);
    }

    @GetMapping("/{id}")
    public PropositionRecolteResponse getPropositionById(
            @PathVariable Long id) {
        return propositionRecolteService.getPropositionById(id);
    }

    @PatchMapping("/{id}/decision")
    @PreAuthorize("hasAnyRole('ADMIN','RESPONSABLE_COOPERATIVE')")
    public PropositionRecolteResponse traiterDecision(
            @PathVariable Long id,
            @Valid @RequestBody TraiterPropositionRequest request) {
        return propositionRecolteService.traiterDecision(id, request);
    }

    @PatchMapping("/{id}/reception")
    @PreAuthorize("hasAnyRole('ADMIN','RESPONSABLE_COOPERATIVE','AGRICULTEUR')")
    public PropositionRecolteResponse enregistrerReception(
            @PathVariable Long id,
            @Valid @RequestBody ReceptionRecolteRequest request) {
        return propositionRecolteService.enregistrerReception(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteProposition(
            @PathVariable Long id) {
        propositionRecolteService.deleteProposition(id);
        return ResponseEntity.noContent().build();
    }
}

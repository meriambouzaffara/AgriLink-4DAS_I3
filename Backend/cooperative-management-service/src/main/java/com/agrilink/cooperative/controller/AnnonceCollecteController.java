package com.agrilink.cooperative.controller;

import com.agrilink.cooperative.dto.AnnonceCollecteRequest;
import com.agrilink.cooperative.dto.AnnonceCollecteResponse;
import com.agrilink.cooperative.dto.PropositionRecolteRequest;
import com.agrilink.cooperative.dto.PropositionRecolteResponse;
import com.agrilink.cooperative.entity.StatutAnnonce;
import com.agrilink.cooperative.service.AnnonceCollecteService;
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
@RequestMapping("/api/ms5/annonces-collecte")
@RequiredArgsConstructor
public class AnnonceCollecteController {

    private final AnnonceCollecteService annonceCollecteService;
    private final PropositionRecolteService propositionRecolteService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','RESPONSABLE_COOPERATIVE')")
    public ResponseEntity<AnnonceCollecteResponse> createAnnonce(@Valid @RequestBody AnnonceCollecteRequest request) {
        AnnonceCollecteResponse created = annonceCollecteService.createAnnonce(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.getId()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    public List<AnnonceCollecteResponse> getAllAnnonces(
            @RequestParam(required = false) StatutAnnonce statut,
            @RequestParam(required = false) Long responsableId) {
        return annonceCollecteService.getAllAnnonces(statut, responsableId);
    }

    @GetMapping("/{id}")
    public AnnonceCollecteResponse getAnnonceById(
            @PathVariable Long id) {
        return annonceCollecteService.getAnnonceById(id);
    }

    @GetMapping("/{id}/propositions")
    public List<PropositionRecolteResponse> findPropositions(
            @PathVariable Long id) {
        annonceCollecteService.getAnnonceById(id);
        return propositionRecolteService.getAllPropositions(id, null, null);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','RESPONSABLE_COOPERATIVE')")
    public AnnonceCollecteResponse updateAnnonce(
            @PathVariable Long id,
            @Valid @RequestBody AnnonceCollecteRequest request) {
        return annonceCollecteService.updateAnnonce(id, request);
    }

    @PatchMapping("/{id}/cloturer")
    @PreAuthorize("hasAnyRole('ADMIN','RESPONSABLE_COOPERATIVE')")
    public AnnonceCollecteResponse cloturerAnnonce(
            @PathVariable Long id) {
        return annonceCollecteService.cloturerAnnonce(id);
    }

    @PatchMapping("/{id}/annuler")
    @PreAuthorize("hasAnyRole('ADMIN','RESPONSABLE_COOPERATIVE')")
    public AnnonceCollecteResponse annulerAnnonce(
            @PathVariable Long id) {
        return annonceCollecteService.annulerAnnonce(id);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteAnnonce(
            @PathVariable Long id) {
        annonceCollecteService.deleteAnnonce(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/propositions")
    @PreAuthorize("hasAnyRole('ADMIN','AGRICULTEUR')")
    public ResponseEntity<PropositionRecolteResponse> submitProposition(
            @PathVariable Long id,
            @Valid @RequestBody PropositionRecolteRequest request) {
        PropositionRecolteResponse created = propositionRecolteService.createProposition(id, request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/ms5/propositions/{id}").buildAndExpand(created.getId()).toUri();
        return ResponseEntity.created(location).body(created);
    }
}

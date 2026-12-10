package com.agrilink.cooperative.controller;

import com.agrilink.cooperative.dto.AnnonceCollecteRequest;
import com.agrilink.cooperative.dto.AnnonceCollecteResponse;
import com.agrilink.cooperative.dto.PropositionRecolteRequest;
import com.agrilink.cooperative.dto.PropositionRecolteResponse;
import com.agrilink.cooperative.entity.StatutAnnonce;
import com.agrilink.cooperative.service.AnnonceCollecteService;
import com.agrilink.cooperative.service.PropositionRecolteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/ms5/annonces-collecte")
@RequiredArgsConstructor
@Tag(name = "Annonces Collecte", description = "Manage collection announcements")
public class AnnonceCollecteController {

    private final AnnonceCollecteService annonceCollecteService;
    private final PropositionRecolteService propositionRecolteService;

    @PostMapping
    @Operation(summary = "Create a collection announcement for a client need")
    @ApiResponse(responseCode = "201", description = "Announcement created")
    @ApiResponse(responseCode = "400", description = "Invalid input",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Client need not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Client need already has an announcement or invalid state",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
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
    public AnnonceCollecteResponse updateAnnonce(
            @PathVariable Long id,
            @Valid @RequestBody AnnonceCollecteRequest request) {
        return annonceCollecteService.updateAnnonce(id, request);
    }

    @PatchMapping("/{id}/cloturer")
    public AnnonceCollecteResponse cloturerAnnonce(
            @PathVariable Long id) {
        return annonceCollecteService.cloturerAnnonce(id);
    }

    @PatchMapping("/{id}/annuler")
    public AnnonceCollecteResponse annulerAnnonce(
            @PathVariable Long id) {
        return annonceCollecteService.annulerAnnonce(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteAnnonce(
            @PathVariable Long id) {
        annonceCollecteService.deleteAnnonce(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/propositions")
    @Operation(summary = "Submit a harvest proposition for an announcement")
    @ApiResponse(responseCode = "201", description = "Proposition created")
    @ApiResponse(responseCode = "400", description = "Invalid input",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Announcement not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Announcement is not open",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<PropositionRecolteResponse> submitProposition(
            @Parameter(description = "Announcement id", example = "1") @PathVariable Long id,
            @Valid @RequestBody PropositionRecolteRequest request) {
        PropositionRecolteResponse created = propositionRecolteService.createProposition(id, request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/ms5/propositions/{id}").buildAndExpand(created.getId()).toUri();
        return ResponseEntity.created(location).body(created);
    }
}

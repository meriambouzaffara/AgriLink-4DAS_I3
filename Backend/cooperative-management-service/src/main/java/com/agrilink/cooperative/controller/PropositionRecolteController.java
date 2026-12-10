package com.agrilink.cooperative.controller;

import com.agrilink.cooperative.dto.PropositionRecolteRequest;
import com.agrilink.cooperative.dto.PropositionRecolteResponse;
import com.agrilink.cooperative.dto.ReceptionRecolteRequest;
import com.agrilink.cooperative.dto.TraiterPropositionRequest;
import com.agrilink.cooperative.entity.StatutProposition;
import com.agrilink.cooperative.service.PropositionRecolteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/ms5/propositions")
@RequiredArgsConstructor
@Tag(name = "Propositions Recolte", description = "Manage farmer harvest propositions")
public class PropositionRecolteController {

    private final PropositionRecolteService propositionRecolteService;

    @PostMapping("/annonce/{annonceId}")
    @Operation(summary = "Submit a harvest proposition for an announcement")
    @ApiResponse(responseCode = "201", description = "Proposition created")
    @ApiResponse(responseCode = "400", description = "Invalid input",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Announcement not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Announcement is not open",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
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
    public PropositionRecolteResponse traiterDecision(
            @PathVariable Long id,
            @Valid @RequestBody TraiterPropositionRequest request) {
        return propositionRecolteService.traiterDecision(id, request);
    }

    @PatchMapping("/{id}/reception")
    public PropositionRecolteResponse enregistrerReception(
            @PathVariable Long id,
            @Valid @RequestBody ReceptionRecolteRequest request) {
        return propositionRecolteService.enregistrerReception(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteProposition(
            @PathVariable Long id) {
        propositionRecolteService.deleteProposition(id);
        return ResponseEntity.noContent().build();
    }
}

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
            @Parameter(description = "Announcement id", example = "1") @PathVariable Long annonceId,
            @Valid @RequestBody PropositionRecolteRequest request) {
        PropositionRecolteResponse created = propositionRecolteService.createProposition(annonceId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/ms5/propositions/{id}").buildAndExpand(created.getId()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "List harvest propositions", description = "All filters are optional; newest propositions first.")
    @ApiResponse(responseCode = "200", description = "List of propositions")
    public List<PropositionRecolteResponse> getAllPropositions(
            @Parameter(description = "Filter by announcement id") @RequestParam(required = false) Long annonceId,
            @Parameter(description = "Filter by farmer id") @RequestParam(required = false) Long agriculteurId,
            @Parameter(description = "Filter by status") @RequestParam(required = false) StatutProposition statut) {
        return propositionRecolteService.getAllPropositions(annonceId, agriculteurId, statut);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a proposition by id")
    @ApiResponse(responseCode = "200", description = "Proposition found")
    @ApiResponse(responseCode = "404", description = "Proposition not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public PropositionRecolteResponse getPropositionById(
            @Parameter(description = "Proposition id", example = "1") @PathVariable Long id) {
        return propositionRecolteService.getPropositionById(id);
    }

    @PatchMapping("/{id}/decision")
    @Operation(summary = "Accept, partially accept, or reject a proposition")
    @ApiResponse(responseCode = "200", description = "Decision applied")
    @ApiResponse(responseCode = "400", description = "Invalid input",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Proposition not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Invalid decision or status transition",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public PropositionRecolteResponse traiterDecision(
            @Parameter(description = "Proposition id", example = "1") @PathVariable Long id,
            @Valid @RequestBody TraiterPropositionRequest request) {
        return propositionRecolteService.traiterDecision(id, request);
    }

    @PatchMapping("/{id}/reception")
    @Operation(summary = "Record actual received harvest quantity at the depot")
    @ApiResponse(responseCode = "200", description = "Reception recorded")
    @ApiResponse(responseCode = "400", description = "Invalid input",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Proposition not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Proposition is not in an accepted state",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public PropositionRecolteResponse enregistrerReception(
            @Parameter(description = "Proposition id", example = "1") @PathVariable Long id,
            @Valid @RequestBody ReceptionRecolteRequest request) {
        return propositionRecolteService.enregistrerReception(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a proposition", description = "Refused (409) if the proposition has already been received.")
    @ApiResponse(responseCode = "204", description = "Proposition deleted")
    @ApiResponse(responseCode = "404", description = "Proposition not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Proposition already received",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<Void> deleteProposition(
            @Parameter(description = "Proposition id", example = "1") @PathVariable Long id) {
        propositionRecolteService.deleteProposition(id);
        return ResponseEntity.noContent().build();
    }
}

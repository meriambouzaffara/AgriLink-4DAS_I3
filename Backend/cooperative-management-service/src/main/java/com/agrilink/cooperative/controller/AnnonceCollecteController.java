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
import org.springframework.http.ProblemDetail;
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
    @Operation(summary = "List collection announcements", description = "Both filters are optional; newest announcements first.")
    @ApiResponse(responseCode = "200", description = "List of collection announcements")
    public List<AnnonceCollecteResponse> getAllAnnonces(
            @Parameter(description = "Filter by status") @RequestParam(required = false) StatutAnnonce statut,
            @Parameter(description = "Filter by cooperative manager id") @RequestParam(required = false) Long responsableId) {
        return annonceCollecteService.getAllAnnonces(statut, responsableId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a collection announcement by id")
    @ApiResponse(responseCode = "200", description = "Announcement found")
    @ApiResponse(responseCode = "404", description = "Announcement not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public AnnonceCollecteResponse getAnnonceById(
            @Parameter(description = "Announcement id", example = "1") @PathVariable Long id) {
        return annonceCollecteService.getAnnonceById(id);
    }

    @GetMapping("/{id}/propositions")
    @Operation(summary = "List harvest propositions of an announcement")
    @ApiResponse(responseCode = "200", description = "Propositions of the announcement")
    @ApiResponse(responseCode = "404", description = "Announcement not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public List<PropositionRecolteResponse> findPropositions(
            @Parameter(description = "Announcement id", example = "1") @PathVariable Long id) {
        annonceCollecteService.getAnnonceById(id);
        return propositionRecolteService.getAllPropositions(id, null, null);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a collection announcement")
    @ApiResponse(responseCode = "200", description = "Announcement updated")
    @ApiResponse(responseCode = "400", description = "Invalid input",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Announcement not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Announcement is closed or cancelled",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public AnnonceCollecteResponse updateAnnonce(
            @Parameter(description = "Announcement id", example = "1") @PathVariable Long id,
            @Valid @RequestBody AnnonceCollecteRequest request) {
        return annonceCollecteService.updateAnnonce(id, request);
    }

    @PatchMapping("/{id}/cloturer")
    @Operation(summary = "Close a collection announcement")
    @ApiResponse(responseCode = "200", description = "Announcement closed")
    @ApiResponse(responseCode = "404", description = "Announcement not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Cancelled announcement cannot be closed",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public AnnonceCollecteResponse cloturerAnnonce(
            @Parameter(description = "Announcement id", example = "1") @PathVariable Long id) {
        return annonceCollecteService.cloturerAnnonce(id);
    }

    @PatchMapping("/{id}/annuler")
    @Operation(summary = "Cancel a collection announcement")
    @ApiResponse(responseCode = "200", description = "Announcement cancelled")
    @ApiResponse(responseCode = "404", description = "Announcement not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public AnnonceCollecteResponse annulerAnnonce(
            @Parameter(description = "Announcement id", example = "1") @PathVariable Long id) {
        return annonceCollecteService.annulerAnnonce(id);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a collection announcement", description = "Refused (409) if the announcement already has propositions.")
    @ApiResponse(responseCode = "204", description = "Announcement deleted")
    @ApiResponse(responseCode = "404", description = "Announcement not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Announcement still has propositions",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<Void> deleteAnnonce(
            @Parameter(description = "Announcement id", example = "1") @PathVariable Long id) {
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

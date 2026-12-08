package com.agrilink.cooperative.controller;

import com.agrilink.cooperative.dto.BesoinClientRequest;
import com.agrilink.cooperative.dto.BesoinClientResponse;
import com.agrilink.cooperative.entity.StatutBesoin;
import com.agrilink.cooperative.service.BesoinClientService;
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
@RequestMapping("/api/ms5/besoins")
@RequiredArgsConstructor
@Tag(name = "Besoins Clients", description = "Manage client agricultural needs")
public class BesoinClientController {

    private final BesoinClientService besoinClientService;

    @PostMapping
    @Operation(summary = "Create a client need")
    @ApiResponse(responseCode = "201", description = "Client need created")
    @ApiResponse(responseCode = "400", description = "Invalid input",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<BesoinClientResponse> createBesoin(@Valid @RequestBody BesoinClientRequest request) {
        BesoinClientResponse created = besoinClientService.createBesoin(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.getId()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "List client needs", description = "All filters are optional; newest needs first.")
    @ApiResponse(responseCode = "200", description = "List of client needs")
    public List<BesoinClientResponse> getAllBesoins(
            @Parameter(description = "Filter by client id") @RequestParam(required = false) Long clientId,
            @Parameter(description = "Filter by product id") @RequestParam(required = false) Long productId,
            @Parameter(description = "Filter by status") @RequestParam(required = false) StatutBesoin statut) {
        return besoinClientService.getAllBesoins(clientId, productId, statut);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a client need by id")
    @ApiResponse(responseCode = "200", description = "Client need found")
    @ApiResponse(responseCode = "404", description = "Client need not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public BesoinClientResponse getBesoinById(
            @Parameter(description = "Client need id", example = "1") @PathVariable Long id) {
        return besoinClientService.getBesoinById(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a client need")
    @ApiResponse(responseCode = "200", description = "Client need updated")
    @ApiResponse(responseCode = "400", description = "Invalid input",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Client need not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Client need cannot be modified in its current status",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public BesoinClientResponse updateBesoin(
            @Parameter(description = "Client need id", example = "1") @PathVariable Long id,
            @Valid @RequestBody BesoinClientRequest request) {
        return besoinClientService.updateBesoin(id, request);
    }

    @PatchMapping("/{id}/annuler")
    @Operation(summary = "Cancel a client need")
    @ApiResponse(responseCode = "200", description = "Client need cancelled")
    @ApiResponse(responseCode = "404", description = "Client need not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Client need already satisfied",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public BesoinClientResponse annulerBesoin(
            @Parameter(description = "Client need id", example = "1") @PathVariable Long id) {
        return besoinClientService.annulerBesoin(id);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a client need", description = "Refused (409) if an announcement already covers this need.")
    @ApiResponse(responseCode = "204", description = "Client need deleted")
    @ApiResponse(responseCode = "404", description = "Client need not found",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Client need linked to a collection announcement",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<Void> deleteBesoin(
            @Parameter(description = "Client need id", example = "1") @PathVariable Long id) {
        besoinClientService.deleteBesoin(id);
        return ResponseEntity.noContent().build();
    }
}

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
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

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
    public List<BesoinClientResponse> getAllBesoins(
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) UUID productId,
            @RequestParam(required = false) StatutBesoin statut) {
        return besoinClientService.getAllBesoins(clientId, productId, statut);
    }

    @GetMapping("/{id}")
    public BesoinClientResponse getBesoinById(
            @PathVariable Long id) {
        return besoinClientService.getBesoinById(id);
    }

    @PutMapping("/{id}")
    public BesoinClientResponse updateBesoin(
            @PathVariable Long id,
            @Valid @RequestBody BesoinClientRequest request) {
        return besoinClientService.updateBesoin(id, request);
    }

    @PatchMapping("/{id}/annuler")
    public BesoinClientResponse annulerBesoin(
            @PathVariable Long id) {
        return besoinClientService.annulerBesoin(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBesoin(
            @PathVariable Long id) {
        besoinClientService.deleteBesoin(id);
        return ResponseEntity.noContent().build();
    }
}

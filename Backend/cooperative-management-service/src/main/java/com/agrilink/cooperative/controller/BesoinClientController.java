package com.agrilink.cooperative.controller;

import com.agrilink.cooperative.dto.BesoinClientRequest;
import com.agrilink.cooperative.dto.BesoinClientResponse;
import com.agrilink.cooperative.entity.StatutBesoin;
import com.agrilink.cooperative.service.BesoinClientService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/ms5/besoins")
@RequiredArgsConstructor
public class BesoinClientController {

    private final BesoinClientService besoinClientService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','CLIENT','RESPONSABLE_COOPERATIVE')")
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
    @PreAuthorize("hasAnyRole('ADMIN','CLIENT','RESPONSABLE_COOPERATIVE')")
    public BesoinClientResponse updateBesoin(
            @PathVariable Long id,
            @Valid @RequestBody BesoinClientRequest request) {
        return besoinClientService.updateBesoin(id, request);
    }

    @PatchMapping("/{id}/annuler")
    @PreAuthorize("hasAnyRole('ADMIN','CLIENT','RESPONSABLE_COOPERATIVE')")
    public BesoinClientResponse annulerBesoin(
            @PathVariable Long id) {
        return besoinClientService.annulerBesoin(id);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteBesoin(
            @PathVariable Long id) {
        besoinClientService.deleteBesoin(id);
        return ResponseEntity.noContent().build();
    }
}

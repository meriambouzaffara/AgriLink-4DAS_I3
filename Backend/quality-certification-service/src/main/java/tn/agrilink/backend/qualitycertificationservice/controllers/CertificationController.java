package tn.agrilink.backend.qualitycertificationservice.controllers;

import lombok.AllArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.*;
import tn.agrilink.backend.qualitycertificationservice.dto.CertificationDTO;
import tn.agrilink.backend.qualitycertificationservice.dto.ChangerStatutCertificationDTO;
import tn.agrilink.backend.qualitycertificationservice.dto.RecolteRemoteDTO;
import tn.agrilink.backend.qualitycertificationservice.services.ICertificationService;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@RestController
@RequestMapping("/api/qualite-agricole/certifications")
@AllArgsConstructor
public class CertificationController {

    private final ICertificationService service;

    // Créer une certification
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CertificationDTO add(
            @ModelAttribute CertificationDTO dto,
            @RequestPart(value = "document", required = false) MultipartFile document) {
        return service.add(dto, document);
    }

    // Consulter toutes les certifications
    @GetMapping
    public List<CertificationDTO> retrieveAll() {
        return service.retrieveAll();
    }

    // Toutes les récoltes de MS2, sans les règles d'éligibilité propres aux contrôles qualité.
    @GetMapping("/recoltes-disponibles")
    public List<RecolteRemoteDTO> getRecoltesPourCertification() {
        return service.getRecoltesPourCertification();
    }

    // Consulter une certification par ID
    @GetMapping("/{id}")
    public CertificationDTO retrieve(@PathVariable Long id) {
        return service.retrieve(id);
    }

    // Modifier une certification
    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CertificationDTO update(
            @PathVariable Long id,
            @ModelAttribute CertificationDTO dto,
            @RequestPart(value = "document", required = false) MultipartFile document) {
        return service.update(id, dto, document);
    }

    @GetMapping("/{id}/document")
    public ResponseEntity<Resource> consulterDocument(@PathVariable Long id) {
        return documentResponse(id, false);
    }

    @GetMapping("/{id}/document/telecharger")
    public ResponseEntity<Resource> telechargerDocument(@PathVariable Long id) {
        return documentResponse(id, true);
    }

    private ResponseEntity<Resource> documentResponse(Long id, boolean download) {
        var document = service.getDocument(id, download);
        ContentDisposition disposition = (download
                ? ContentDisposition.attachment()
                : ContentDisposition.inline())
                .filename(document.originalName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(document.contentType()))
                .contentLength(document.size())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore().cachePrivate().mustRevalidate().maxAge(Duration.ZERO))
                .body(document.resource());
    }

    // Modifier le statut d'une certification
    @PatchMapping("/{id}/statut")
    public CertificationDTO changerStatut(
            @PathVariable Long id,
            @RequestBody ChangerStatutCertificationDTO dto) {
        return service.changerStatut(id, dto.getStatut());
    }

    // Archiver une certification

    // Archiver une certification
    @PatchMapping("/{id}/archivage")
    public Map<String, String> archive(@PathVariable Long id) {

        service.archive(id);

        return Map.of(
                "message",
                "La certification a été archivée avec succès."
        );
    }


    // Rechercher les certifications par nom
    @GetMapping("/recherche")
    public List<CertificationDTO> rechercherParNom(
            @RequestParam String nom) {
        return service.rechercherParNom(nom);
    }

    // Consulter les certifications associées à une récolte
    @GetMapping("/recolte/{recolteId}")
    public List<CertificationDTO> rechercherParRecolte(
            @PathVariable UUID recolteId) {
        return service.rechercherParRecolte(recolteId);
    }
}

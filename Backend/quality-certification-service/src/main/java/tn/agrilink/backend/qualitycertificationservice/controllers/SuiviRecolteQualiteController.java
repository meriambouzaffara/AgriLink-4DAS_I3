package tn.agrilink.backend.qualitycertificationservice.controllers;

import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.agrilink.backend.qualitycertificationservice.dto.SuiviRecolteQualiteDTO;
import tn.agrilink.backend.qualitycertificationservice.services.SuiviRecolteQualiteService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/qualite-agricole/suivis-recoltes")
@AllArgsConstructor
public class SuiviRecolteQualiteController {

    private final SuiviRecolteQualiteService suiviRecolteQualiteService;

    @GetMapping
    public List<SuiviRecolteQualiteDTO> listerTousLesSuivis() {
        return suiviRecolteQualiteService.listerTousLesSuivis();
    }

    @GetMapping("/recolte/{recolteId}")
    public SuiviRecolteQualiteDTO consulterParRecolte(@PathVariable UUID recolteId) {
        return suiviRecolteQualiteService.consulterParRecolteId(recolteId);
    }
}

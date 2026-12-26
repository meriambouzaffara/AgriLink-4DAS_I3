package tn.agrilink.backend.qualitycertificationservice.controllers;

import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.agrilink.backend.qualitycertificationservice.services.SuiviRecolteQualiteService;

import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/qualite-agricole/public")
@AllArgsConstructor
public class PublicQualityController {

    private final SuiviRecolteQualiteService suiviRecolteQualiteService;

    @GetMapping("/produits-controles")
    public Set<UUID> listerProduitsControles() {
        return suiviRecolteQualiteService.listerProduitsControles();
    }

    @GetMapping("/offres-controlees")
    public Set<String> listerOffresControlees() {
        return suiviRecolteQualiteService.listerOffresControlees();
    }
}

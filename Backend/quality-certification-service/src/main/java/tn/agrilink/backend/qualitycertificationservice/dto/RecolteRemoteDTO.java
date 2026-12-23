package tn.agrilink.backend.qualitycertificationservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class RecolteRemoteDTO {

    private UUID id;
    private UUID produitId;
    private UUID agriculteurId;
    private Double quantiteTotale;
    private Double quantiteDisponible;
    private LocalDate dateRecolte;
    private LocalDate dateDisponibilite;
    private String description;
    private String statut;
    // Métadonnées calculées par MS6 et ignorées lors de la désérialisation depuis MS2.
    private boolean mesuresCorrectivesRequises;
    private String motifDerniereNonConformite;

    public RecolteRemoteDTO(UUID id, UUID produitId, UUID agriculteurId,
                            Double quantiteTotale, Double quantiteDisponible,
                            LocalDate dateRecolte, LocalDate dateDisponibilite,
                            String description, String statut) {
        this.id = id;
        this.produitId = produitId;
        this.agriculteurId = agriculteurId;
        this.quantiteTotale = quantiteTotale;
        this.quantiteDisponible = quantiteDisponible;
        this.dateRecolte = dateRecolte;
        this.dateDisponibilite = dateDisponibilite;
        this.description = description;
        this.statut = statut;
    }
}

package tn.agrilink.backend.qualitycertificationservice.dto;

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
}
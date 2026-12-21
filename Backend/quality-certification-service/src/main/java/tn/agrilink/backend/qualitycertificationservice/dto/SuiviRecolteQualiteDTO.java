package tn.agrilink.backend.qualitycertificationservice.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.agrilink.backend.qualitycertificationservice.entity.SuiviRecolteQualite.StatutSuiviQualite;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SuiviRecolteQualiteDTO {

    private Long idSuivi;
    private UUID recolteId;
    private UUID productId;
    private UUID agriculteurId;
    private Double totalQuantity;
    private LocalDate harvestDate;
    private StatutSuiviQualite statutSuivi;
    private String eventId;
    private LocalDateTime dateDeclarationRecue;
    private String observationsInitiales;
}

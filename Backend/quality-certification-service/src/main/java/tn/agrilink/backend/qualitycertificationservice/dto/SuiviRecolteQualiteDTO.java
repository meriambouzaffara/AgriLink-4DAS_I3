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
    private String agriculteurFirstName;
    private String agriculteurLastName;
    private String agriculteurPhone;
    private String agriculteurAddress;
    private String agriculteurStatus;

    public SuiviRecolteQualiteDTO(
            Long idSuivi,
            UUID recolteId,
            UUID productId,
            UUID agriculteurId,
            Double totalQuantity,
            LocalDate harvestDate,
            StatutSuiviQualite statutSuivi,
            String eventId,
            LocalDateTime dateDeclarationRecue,
            String observationsInitiales) {
        this(idSuivi, recolteId, productId, agriculteurId, totalQuantity, harvestDate,
                statutSuivi, eventId, dateDeclarationRecue, observationsInitiales,
                null, null, null, null, null);
    }
}

package com.agrilink.cooperative.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Data used to create or update a collection announcement")
public class AnnonceCollecteRequest {

    @Schema(description = "Client need identifier", example = "1")
    @NotNull(message = "L'identifiant du besoin client est obligatoire")
    private Long besoinId;

    @Schema(description = "Cooperative manager identifier", example = "501")
    @NotNull(message = "L'identifiant du responsable de cooperative est obligatoire")
    private Long responsableId;

    @Schema(description = "Target quantity to collect", example = "100.00")
    @NotNull(message = "La quantite objectif est obligatoire")
    @DecimalMin(value = "0.01", message = "La quantite objectif doit etre superieure a 0")
    private BigDecimal quantiteObjectif;

    @Schema(description = "Submission deadline (yyyy-MM-dd)", example = "2026-12-20", type = "string", format = "date")
    @NotNull(message = "La date limite est obligatoire")
    @FutureOrPresent(message = "La date limite ne peut pas etre passee")
    private LocalDate dateLimite;

    @Schema(description = "Optional announcement description", example = "Appel a collecte aupres des producteurs")
    @Size(max = 1000, message = "La description ne doit pas depasser 1000 caracteres")
    private String description;
}

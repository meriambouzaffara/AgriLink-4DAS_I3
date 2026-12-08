package com.agrilink.cooperative.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Data used by a farmer to submit a harvest proposition")
public class PropositionRecolteRequest {

    @Schema(description = "Optional announcement id (taken from URL path)", example = "1")
    private Long annonceId;

    @Schema(description = "Farmer identifier", example = "12")
    @NotNull(message = "L'identifiant de l'agriculteur est obligatoire")
    private Long agriculteurId;

    @Schema(description = "Harvest identifier", example = "301")
    @NotNull(message = "L'identifiant de la recolte est obligatoire")
    private Long recolteId;

    @Schema(description = "Proposed harvest quantity", example = "40.00")
    @NotNull(message = "La quantite proposee est obligatoire")
    @DecimalMin(value = "0.01", message = "La quantite proposee doit etre superieure a 0")
    private BigDecimal quantiteProposee;

    @Schema(description = "Optional farmer comment", example = "40 kg de bonne qualite")
    @Size(max = 1000, message = "Le commentaire ne doit pas depasser 1000 caracteres")
    private String commentaire;
}

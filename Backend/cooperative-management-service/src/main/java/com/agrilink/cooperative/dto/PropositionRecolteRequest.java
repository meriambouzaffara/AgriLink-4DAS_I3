package com.agrilink.cooperative.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PropositionRecolteRequest {

    private Long annonceId;

    @NotNull(message = "L'identifiant de l'agriculteur est obligatoire")
    private Long agriculteurId;

    @NotNull(message = "L'identifiant de la recolte est obligatoire")
    private UUID recolteId;

    @NotNull(message = "La quantite proposee est obligatoire")
    @DecimalMin(value = "0.01", message = "La quantite proposee doit etre superieure a 0")
    private BigDecimal quantiteProposee;

    @Size(max = 1000, message = "Le commentaire ne doit pas depasser 1000 caracteres")
    private String commentaire;
}

package com.agrilink.cooperative.dto;

import com.agrilink.cooperative.entity.StatutProposition;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Harvest proposition returned by the API")
public class PropositionRecolteResponse {

    @Schema(example = "1")
    private Long id;

    @Schema(example = "1")
    private Long annonceId;

    @Schema(example = "12")
    private Long agriculteurId;

    @Schema(example = "301")
    private Long recolteId;

    @Schema(example = "40.00")
    private BigDecimal quantiteProposee;

    @Schema(example = "40.00")
    private BigDecimal quantiteAcceptee;

    @Schema(example = "40.00")
    private BigDecimal quantiteRecue;

    private LocalDateTime dateProposition;
    private LocalDateTime dateReception;

    @Schema(example = "EN_ATTENTE")
    private StatutProposition statut;

    @Schema(example = "40 kg de bonne qualite")
    private String commentaire;
}

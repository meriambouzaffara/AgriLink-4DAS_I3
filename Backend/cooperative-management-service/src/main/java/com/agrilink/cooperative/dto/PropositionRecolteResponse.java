package com.agrilink.cooperative.dto;

import com.agrilink.cooperative.entity.StatutProposition;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Harvest proposition returned by the API")
public class PropositionRecolteResponse {

    @Schema(example = "1")
    private Long id;

    private Long annonceId;

    private Long agriculteurId;

    private UUID recolteId;

    private BigDecimal quantiteProposee;

    private BigDecimal quantiteAcceptee;

    private BigDecimal quantiteRecue;

    private LocalDateTime dateProposition;
    private LocalDateTime dateReception;

    private StatutProposition statut;

    private String commentaire;
}

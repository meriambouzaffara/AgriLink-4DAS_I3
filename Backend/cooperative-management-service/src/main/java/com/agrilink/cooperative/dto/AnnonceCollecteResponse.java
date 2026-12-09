package com.agrilink.cooperative.dto;

import com.agrilink.cooperative.entity.StatutAnnonce;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Collection announcement returned by the API")
public class AnnonceCollecteResponse {

    @Schema(example = "1")
    private Long id;

    @Schema(example = "1")
    private Long besoinId;

    @Schema(example = "501")
    private Long responsableId;

    @Schema(example = "100.00")
    private BigDecimal quantiteObjectif;

    @Schema(example = "0.00")
    private BigDecimal quantiteAcceptee;

    private LocalDateTime datePublication;

    @Schema(example = "2026-12-20", type = "string", format = "date")
    private LocalDate dateLimite;

    @Schema(example = "Appel a collecte aupres des producteurs")
    private String description;

    @Schema(example = "OUVERTE")
    private StatutAnnonce statut;

    @Schema(example = "0")
    private int nombrePropositions;
}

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

    private Long besoinId;

    private Long responsableId;

    private BigDecimal quantiteObjectif;

    private BigDecimal quantiteAcceptee;

    private LocalDateTime datePublication;

    private LocalDate dateLimite;

    private String description;

    private StatutAnnonce statut;

    private int nombrePropositions;
}

package com.agrilink.cooperative.dto;

import com.agrilink.cooperative.entity.StatutBesoin;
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
@Schema(description = "Client need returned by the API")
public class BesoinClientResponse {

    @Schema(example = "1")
    private Long id;

    @Schema(example = "101")
    private Long clientId;

    @Schema(example = "202")
    private Long productId;

    @Schema(example = "100.00")
    private BigDecimal quantiteDemandee;

    @Schema(example = "2026-12-31", type = "string", format = "date")
    private LocalDate dateSouhaitee;

    @Schema(example = "Besoin urgent de 100 kg")
    private String description;

    @Schema(example = "EN_ATTENTE")
    private StatutBesoin statut;

    private LocalDateTime dateCreation;

    @Schema(example = "1")
    private Long annonceCollecteId;
}

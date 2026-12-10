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
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Client need returned by the API")
public class BesoinClientResponse {

    @Schema(example = "1")
    private Long id;

    private Long clientId;

    private UUID productId;

    private BigDecimal quantiteDemandee;

    private LocalDate dateSouhaitee;

    private String description;

    private StatutBesoin statut;

    private LocalDateTime dateCreation;

    private Long annonceCollecteId;
}

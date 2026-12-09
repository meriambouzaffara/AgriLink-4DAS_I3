package com.agrilink.cooperative.dto;

import com.agrilink.cooperative.entity.StatutProposition;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Decision applied by cooperative manager on a proposition")
public class TraiterPropositionRequest {

    @Schema(description = "Decision status (ACCEPTEE, ACCEPTEE_PARTIELLEMENT, REFUSEE)", example = "ACCEPTEE")
    @NotNull(message = "Le statut est obligatoire")
    private StatutProposition statut;

    @Schema(description = "Accepted quantity (required when accepted)", example = "40.00")
    @DecimalMin(value = "0.00", message = "La quantite acceptee ne peut pas etre negative")
    private BigDecimal quantiteAcceptee;
}

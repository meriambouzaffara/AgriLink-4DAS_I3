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
@Schema(description = "Data used to create or update a client need")
public class BesoinClientRequest {

    @Schema(description = "Client identifier", example = "101")
    @NotNull(message = "L'identifiant du client est obligatoire")
    private Long clientId;

    @Schema(description = "Agricultural product identifier", example = "202")
    @NotNull(message = "L'identifiant du produit est obligatoire")
    private Long productId;

    @Schema(description = "Requested quantity", example = "100.00")
    @NotNull(message = "La quantite demandee est obligatoire")
    @DecimalMin(value = "0.01", message = "La quantite demandee doit etre superieure a 0")
    private BigDecimal quantiteDemandee;

    @Schema(description = "Desired delivery date (yyyy-MM-dd)", example = "2026-12-31", type = "string", format = "date")
    @NotNull(message = "La date souhaitee est obligatoire")
    @FutureOrPresent(message = "La date souhaitee ne peut pas etre passee")
    private LocalDate dateSouhaitee;

    @Schema(description = "Optional description", example = "Besoin urgent de 100 kg")
    @Size(max = 1000, message = "La description ne doit pas depasser 1000 caracteres")
    private String description;
}

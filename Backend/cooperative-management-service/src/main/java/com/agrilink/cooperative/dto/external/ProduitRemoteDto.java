package com.agrilink.cooperative.dto.external;

import java.util.UUID;

public record ProduitRemoteDto(
        UUID id,
        String designation,
        String description,
        String categorie,
        UUID creeParAgriculteurId
) {
}

package com.agrilink.cooperative.dto.external;

import java.util.UUID;

public record RecolteRemoteDto(
        UUID id,
        UUID produitId,
        UUID agriculteurId,
        Double quantiteTotale,
        Double quantiteDisponible,
        String statut
) {
}

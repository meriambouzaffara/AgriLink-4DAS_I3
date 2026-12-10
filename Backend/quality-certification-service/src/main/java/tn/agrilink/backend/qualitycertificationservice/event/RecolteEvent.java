package tn.agrilink.backend.qualitycertificationservice.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class RecolteEvent {

    private String eventId;
    private String eventType;
    private UUID recolteId;
    private UUID productId;
    private UUID agriculteurId;
    private Double totalQuantity;
    private LocalDate harvestDate;
}

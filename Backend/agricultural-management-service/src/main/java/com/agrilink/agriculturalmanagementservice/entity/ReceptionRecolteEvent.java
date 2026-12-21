package com.agrilink.agriculturalmanagementservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "receptions_recoltes_events")
public class ReceptionRecolteEvent {

    @Id
    @Column(name = "evenement_id", nullable = false)
    private UUID evenementId;

    @Column(name = "recolte_id", nullable = false)
    private UUID recolteId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal quantite;

    @Column(name = "traite_le", nullable = false)
    private LocalDateTime traiteLe;

    protected ReceptionRecolteEvent() {
    }

    public ReceptionRecolteEvent(UUID evenementId, UUID recolteId, BigDecimal quantite) {
        this.evenementId = evenementId;
        this.recolteId = recolteId;
        this.quantite = quantite;
        this.traiteLe = LocalDateTime.now();
    }
}

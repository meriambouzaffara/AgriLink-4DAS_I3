package com.agrilink.agriculturalmanagementservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "reservations_recoltes")
public class ReservationRecolte {

    @Id
    @Column(name = "proposition_id")
    private Long propositionId;

    @Column(name = "annonce_id", nullable = false)
    private Long annonceId;

    @Column(name = "recolte_id", nullable = false)
    private UUID recolteId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal quantite;

    protected ReservationRecolte() {
    }

    public ReservationRecolte(Long propositionId, Long annonceId, UUID recolteId, BigDecimal quantite) {
        this.propositionId = propositionId;
        this.annonceId = annonceId;
        this.recolteId = recolteId;
        this.quantite = quantite;
    }

    public Long getAnnonceId() {
        return annonceId;
    }

    public UUID getRecolteId() {
        return recolteId;
    }

    public BigDecimal getQuantite() {
        return quantite;
    }

    public void setQuantite(BigDecimal quantite) {
        this.quantite = quantite;
    }
}

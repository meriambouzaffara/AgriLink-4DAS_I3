package tn.agrilink.backend.qualitycertificationservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "suivi_recoltes_qualite")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SuiviRecolteQualite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idSuivi;

    @Column(nullable = false, unique = true)
    private UUID recolteId;

    @Column(nullable = false)
    private UUID productId;

    @Column(nullable = false)
    private UUID agriculteurId;

    @Column(nullable = false)
    private Double totalQuantity;

    @Column(nullable = false)
    private LocalDate harvestDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private StatutSuiviQualite statutSuivi = StatutSuiviQualite.EN_ATTENTE_CONTROLE;

    @Column(nullable = false, length = 100)
    private String eventId;

    @Column(nullable = false)
    private LocalDateTime dateDeclarationRecue;

    @Column(length = 500)
    private String observationsInitiales;

    public enum StatutSuiviQualite {
        EN_ATTENTE_CONTROLE,
        CONTROLE_EN_COURS,
        CONTROLE_TERMINE,
        EN_ATTENTE_RECEPTION,
        RECEPTION_EN_COURS,
        RECEPTION_NON_CONFORME,
        EN_ATTENTE_STOCKAGE,
        STOCKAGE_EN_COURS,
        STOCKAGE_NON_CONFORME,
        EN_ATTENTE_AVANT_COMMERCIALISATION,
        AVANT_COMMERCIALISATION_EN_COURS,
        AVANT_COMMERCIALISATION_NON_CONFORME,
        EN_ATTENTE_EXPEDITION,
        EXPEDITION_EN_COURS,
        EXPEDITION_NON_CONFORME,
        QUALITE_VALIDEE
    }
}

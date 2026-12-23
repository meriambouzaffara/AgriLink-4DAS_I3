package tn.agrilink.backend.qualitycertificationservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import tn.agrilink.backend.qualitycertificationservice.entity.ControleQualite;
import tn.agrilink.backend.qualitycertificationservice.enums.StatutControle;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.Collection;

@Repository
public interface ControleQualiteRepository
        extends JpaRepository<ControleQualite, Long> {

    // Consulter l'historique des contrôles d'une récolte
    List<ControleQualite> findByRecolteId(UUID recolteId);

    List<ControleQualite> findByRecolteIdIn(Collection<UUID> recolteIds);

    boolean existsByRecolteIdAndStatut(UUID recolteId, StatutControle statut);

    @Query("SELECT DISTINCT c.recolteId FROM ControleQualite c")
    Set<UUID> findControlledRecolteIds();
}

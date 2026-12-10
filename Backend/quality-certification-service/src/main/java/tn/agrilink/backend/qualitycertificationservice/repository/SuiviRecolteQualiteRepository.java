package tn.agrilink.backend.qualitycertificationservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.agrilink.backend.qualitycertificationservice.entity.SuiviRecolteQualite;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SuiviRecolteQualiteRepository extends JpaRepository<SuiviRecolteQualite, Long> {

    Optional<SuiviRecolteQualite> findByRecolteId(UUID recolteId);

    boolean existsByRecolteId(UUID recolteId);

    List<SuiviRecolteQualite> findAllByOrderByDateDeclarationRecueDesc();
}

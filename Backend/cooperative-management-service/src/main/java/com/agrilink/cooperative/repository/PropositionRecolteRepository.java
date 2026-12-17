package com.agrilink.cooperative.repository;

import com.agrilink.cooperative.entity.PropositionRecolte;
import com.agrilink.cooperative.entity.StatutProposition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface PropositionRecolteRepository extends JpaRepository<PropositionRecolte, Long> {

    @Query("""
            select p from PropositionRecolte p join fetch p.annonce a
            where (:annonceId is null or a.id = :annonceId)
              and (:agriculteurId is null or p.agriculteurId = :agriculteurId)
              and (:responsableId is null or a.responsableId = :responsableId)
              and (:statut is null or p.statut = :statut)
            order by p.dateProposition desc, p.id desc
            """)
    List<PropositionRecolte> search(@Param("annonceId") Long annonceId,
                                    @Param("agriculteurId") Long agriculteurId,
                                    @Param("responsableId") Long responsableId,
                                    @Param("statut") StatutProposition statut);

    List<PropositionRecolte> findByAnnonce_Id(Long annonceId);

    List<PropositionRecolte> findByAgriculteurId(Long agriculteurId);

    List<PropositionRecolte> findByAnnonce_IdAndStatut(Long annonceId, StatutProposition statut);
}

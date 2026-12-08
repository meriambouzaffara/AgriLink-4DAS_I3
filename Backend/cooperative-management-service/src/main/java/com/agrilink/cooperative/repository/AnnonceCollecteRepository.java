package com.agrilink.cooperative.repository;

import com.agrilink.cooperative.entity.AnnonceCollecte;
import com.agrilink.cooperative.entity.StatutAnnonce;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AnnonceCollecteRepository extends JpaRepository<AnnonceCollecte, Long> {

    @Query("""
            select distinct a from AnnonceCollecte a
            left join fetch a.besoin
            left join fetch a.propositions
            where (:statut is null or a.statut = :statut)
              and (:responsableId is null or a.responsableId = :responsableId)
            order by a.datePublication desc, a.id desc
            """)
    List<AnnonceCollecte> search(@Param("statut") StatutAnnonce statut,
                                 @Param("responsableId") Long responsableId);

    List<AnnonceCollecte> findByStatut(StatutAnnonce statut);

    List<AnnonceCollecte> findByResponsableId(Long responsableId);

    Optional<AnnonceCollecte> findByBesoin_Id(Long besoinId);

    boolean existsByBesoin_Id(Long besoinId);
}

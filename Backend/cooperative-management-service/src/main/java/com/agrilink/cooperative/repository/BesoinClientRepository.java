package com.agrilink.cooperative.repository;

import com.agrilink.cooperative.entity.BesoinClient;
import com.agrilink.cooperative.entity.StatutBesoin;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface BesoinClientRepository extends JpaRepository<BesoinClient, Long> {

    @Query("""
            select b from BesoinClient b left join fetch b.annonceCollecte
            where (:clientId is null or b.clientId = :clientId)
              and (:productId is null or b.productId = :productId)
              and (:statut is null or b.statut = :statut)
            order by b.dateCreation desc, b.id desc
            """)
    List<BesoinClient> search(@Param("clientId") Long clientId,
                              @Param("productId") UUID productId,
                              @Param("statut") StatutBesoin statut);

    List<BesoinClient> findByClientId(Long clientId);

    List<BesoinClient> findByProductId(UUID productId);

    List<BesoinClient> findByStatut(StatutBesoin statut);
}

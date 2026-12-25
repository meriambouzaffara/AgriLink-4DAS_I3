package com.agrilink.order.repository;

import com.agrilink.order.entity.Ms2OfferReference;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.Optional;

public interface Ms2OfferReferenceRepository extends JpaRepository<Ms2OfferReference, Long> {
    Optional<Ms2OfferReference> findByOfferUuid(String offerUuid);

    @Query(value = "select * from ms3_ms2_offer_references where produit_id = ?1 for update", nativeQuery = true)
    Optional<Ms2OfferReference> lockById(Long produitId);

    // A concurrent first resolution must reuse the winning identity, never replace its owner.
    @Modifying
    @Query(value = """
            insert into ms3_ms2_offer_references
                (offer_uuid, product_uuid, farmer_uuid, product_name, category, image_url, last_unit_price, updated_at)
            values (?1, ?2, ?3, ?4, ?5, ?6, ?7, current_timestamp)
            on duplicate key update offer_uuid = offer_uuid
            """, nativeQuery = true)
    void insertIfAbsent(String offer, String product, String farmer, String name, String category,
                        String image, BigDecimal price);
}

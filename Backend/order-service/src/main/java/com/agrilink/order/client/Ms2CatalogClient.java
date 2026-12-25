package com.agrilink.order.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Profile("integration-ms2")
@FeignClient(name = "agricultural-management-service")
public interface Ms2CatalogClient {
    record Offer(UUID id, UUID produitId, UUID agriculteurId, BigDecimal prix, BigDecimal quantite, String statut) {}
    record Product(UUID id, String designation, String categorie, String imageUrl) {}
    record Harvest(UUID produitId, UUID agriculteurId, BigDecimal quantiteDisponible, String statut) {}

    @GetMapping("/api/ms2/marketplace/offers/{id}")
    Offer offer(@PathVariable("id") UUID id);

    @GetMapping("/api/ms2/products/{id}")
    Product product(@PathVariable("id") UUID id);

    @GetMapping("/api/ms2/recoltes/produit/{produitId}")
    List<Harvest> harvests(@PathVariable("produitId") UUID productId);
}

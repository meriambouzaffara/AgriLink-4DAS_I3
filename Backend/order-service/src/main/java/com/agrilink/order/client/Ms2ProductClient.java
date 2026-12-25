package com.agrilink.order.client;

import com.agrilink.order.client.Ms2CatalogClient.*;
import com.agrilink.order.dto.CatalogReference;
import com.agrilink.order.entity.Ms2OfferReference;
import com.agrilink.order.entity.OrderStockReservation;
import com.agrilink.order.exception.*;
import com.agrilink.order.repository.Ms2OfferReferenceRepository;
import com.agrilink.order.repository.OrderStockReservationRepository;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

@Service
@Profile("integration-ms2")
@RequiredArgsConstructor
@Transactional
public class Ms2ProductClient implements ProductClient {
    private final Ms2CatalogClient catalog;
    private final Ms2OfferReferenceRepository mappings;
    private final OrderStockReservationRepository reservations;

    private record Live(Offer offer, Product product, BigDecimal price, BigDecimal base) {}

    private Live load(UUID id) {
        try {
            Offer offer = catalog.offer(id);
            if (offer == null || !id.equals(offer.id()) || !"PUBLIEE".equals(offer.statut()))
                throw new ResourceNotFoundException("Published offer not found");
            if (offer.produitId() == null || offer.agriculteurId() == null || offer.prix() == null
                    || offer.quantite() == null || offer.quantite().signum() < 0)
                throw new BusinessException("Invalid MS2 offer");
            BigDecimal price = offer.prix().setScale(3, RoundingMode.HALF_UP);
            if (price.signum() <= 0 || price.precision() > 15)
                throw new BusinessException("Invalid MS2 price");
            Product product = catalog.product(offer.produitId());
            if (product == null || !offer.produitId().equals(product.id()) || product.designation() == null
                    || product.designation().isBlank() || product.categorie() == null)
                throw new BusinessException("Invalid MS2 product");
            List<Harvest> harvests = catalog.harvests(product.id());
            if (harvests == null) throw new CatalogUnavailableException(null);
            BigDecimal available = harvests.stream()
                    .filter(h -> product.id().equals(h.produitId()) && offer.agriculteurId().equals(h.agriculteurId()))
                    .filter(h -> "DISPONIBLE".equals(h.statut()) || "PARTIELLEMENT_DISPONIBLE".equals(h.statut()))
                    .map(Harvest::quantiteDisponible).filter(q -> q != null && q.signum() > 0)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return new Live(offer, product, price, available.min(offer.quantite()));
        } catch (FeignException ex) {
            if (ex.status() == 404) throw new ResourceNotFoundException("MS2 offer or product not found");
            throw new CatalogUnavailableException(ex);
        }
    }

    public CatalogReference resolve(UUID offerId) {
        Live live = load(offerId);
        String key = offerId.toString();
        Ms2OfferReference ref = mappings.findByOfferUuid(key).orElseGet(() -> {
            mappings.insertIfAbsent(key, live.product().id().toString(), live.offer().agriculteurId().toString(),
                    live.product().designation(), live.product().categorie(), live.product().imageUrl(), live.price());
            return mappings.findByOfferUuid(key).orElseThrow();
        });
        return refresh(ref, live);
    }

    private CatalogReference refresh(Ms2OfferReference ref, Live live) {
        if (!ref.getProductUuid().equals(live.product().id().toString())
                || !ref.getFarmerUuid().equals(live.offer().agriculteurId().toString()))
            throw new BusinessException("MS2 offer product or seller changed");
        ref.refresh(live.product().designation(), live.product().categorie(), live.product().imageUrl(), live.price());
        BigDecimal stock = live.base().subtract(reservations.reserved(ref.getOfferUuid()))
                .max(BigDecimal.ZERO).setScale(3, RoundingMode.HALF_UP);
        return CatalogReference.from(ref, stock);
    }

    @Transactional(readOnly = true)
    public List<CatalogReference> references(List<Long> ids) {
        return mappings.findAllById(ids).stream().map(ref -> CatalogReference.from(ref, null)).toList();
    }

    @Override
    public ProductInfo getProduct(Long id) {
        var ref = mappings.findById(id).orElseThrow(() -> missing(id));
        var result = refresh(ref, load(UUID.fromString(ref.getOfferUuid())));
        return new ProductInfo(id, result.name(), result.unitPrice(), result.availableQuantity());
    }

    private ResourceNotFoundException missing(Long id) {
        return new ResourceNotFoundException("Product " + id + " not found");
    }

    @Override
    public boolean isAvailable(Long id, BigDecimal quantity) {
        return quantity.signum() > 0 && getProduct(id).availableQuantity().compareTo(quantity) >= 0;
    }

    @Override
    public boolean participatesInOrderTransaction() { return true; }

    @Override
    public void reserveStock(Long orderId, List<StockItem> items) {
        // OrderService already holds the order lock. Lock shared offers in numeric order.
        Map<Long, BigDecimal> totals = new TreeMap<>();
        for (var item : items) {
            if (item.quantity().signum() <= 0) throw new InvalidOrderException("Quantity must be positive");
            totals.merge(item.productId(), item.quantity(), BigDecimal::add);
        }
        var existing = reservations.findByOrderId(orderId);
        if (!existing.isEmpty()) {
            if (existing.size() == totals.size() && existing.stream().allMatch(r ->
                    r.getStatus() == OrderStockReservation.Status.RESERVED && totals.containsKey(r.getProduitId())
                    && r.getQuantity().compareTo(totals.get(r.getProduitId())) == 0)) return;
            throw new BusinessException("Conflicting stock reservation");
        }
        totals.forEach((id, quantity) -> {
            var ref = mappings.lockById(id).orElseThrow(() -> missing(id));
            var current = refresh(ref, load(UUID.fromString(ref.getOfferUuid())));
            if (quantity.compareTo(current.availableQuantity()) > 0)
                throw new BusinessException("Insufficient stock for product " + id);
            reservations.save(new OrderStockReservation(orderId, ref, quantity));
        });
    }

    @Override
    public boolean releaseStock(Long orderId) {
        var rows = reservations.findByOrderId(orderId);
        rows.forEach(OrderStockReservation::release);
        return !rows.isEmpty();
    }
}

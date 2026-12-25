package com.agrilink.order.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "ms3_order_stock_reservations",
        uniqueConstraints = @UniqueConstraint(columnNames = {"order_id", "produit_id"}))
@Getter
@NoArgsConstructor
public class OrderStockReservation {
    public enum Status { RESERVED, RELEASED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long orderId;
    @Column(nullable = false)
    private Long produitId;
    @Column(nullable = false, length = 36)
    private String offerUuid;
    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal quantity;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, columnDefinition = "VARCHAR(16)")
    private Status status;
    @Column(nullable = false)
    private LocalDateTime createdAt;
    private LocalDateTime releasedAt;

    public OrderStockReservation(Long orderId, Ms2OfferReference ref, BigDecimal quantity) {
        this.orderId = orderId;
        this.produitId = ref.getProduitId();
        this.offerUuid = ref.getOfferUuid();
        this.quantity = quantity;
        this.status = Status.RESERVED;
        this.createdAt = LocalDateTime.now();
    }

    public void release() {
        if (status == Status.RESERVED) {
            status = Status.RELEASED;
            releasedAt = LocalDateTime.now();
        }
    }
}


package com.agrilink.order.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "commande")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long clientId;

    @Setter(AccessLevel.NONE)
    @Column(name = "external_order_id", nullable = false, unique = true, updatable = false, columnDefinition = "BINARY(16)")
    private UUID externalOrderId;

    @Column(name = "external_customer_id", columnDefinition = "BINARY(16)")
    private UUID externalCustomerId;

    @Column(length = 500)
    private String deliveryAddress;

    @Column
    private UUID deliveryId;

    @Column(nullable = false)
    private LocalDateTime dateCommande = LocalDateTime.now();

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal montantTotal = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus statut = OrderStatus.PENDING;

    @OneToMany(
            mappedBy = "commande",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<OrderItem> lignes = new ArrayList<>();

    @PrePersist
    public void initializeExternalOrderId() {
        if (externalOrderId == null) {
            externalOrderId = UUID.randomUUID();
        }
    }
}

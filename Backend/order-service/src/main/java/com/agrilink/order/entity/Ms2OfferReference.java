package com.agrilink.order.entity;

import jakarta.persistence.*;
import lombok.Getter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "ms3_ms2_offer_references")
@Getter
public class Ms2OfferReference {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long produitId;
    @Column(nullable = false, unique = true, length = 36, updatable = false)
    private String offerUuid;
    @Column(nullable = false, length = 36, updatable = false)
    private String productUuid;
    @Column(nullable = false, length = 36, updatable = false)
    private String farmerUuid;
    @Column(nullable = false, length = 120)
    private String productName;
    @Column(nullable = false, length = 64)
    private String category;
    @Column(length = 2048)
    private String imageUrl;
    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal lastUnitPrice;
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public void refresh(String name, String category, String imageUrl, BigDecimal price) {
        this.productName = name;
        this.category = category;
        this.imageUrl = imageUrl;
        this.lastUnitPrice = price;
        this.updatedAt = LocalDateTime.now();
    }
}

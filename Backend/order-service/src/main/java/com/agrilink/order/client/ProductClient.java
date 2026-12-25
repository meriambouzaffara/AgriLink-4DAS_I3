package com.agrilink.order.client;

import java.math.BigDecimal;
import java.util.List;

public interface ProductClient {
    /** Database-backed reservations roll back with the order, unlike the demo inventory. */
    default boolean participatesInOrderTransaction() { return false; }

    ProductInfo getProduct(Long productId);

    default BigDecimal getUnitPrice(Long productId) {
        return getProduct(productId).unitPrice();
    }

    boolean isAvailable(Long productId, BigDecimal quantity);

    /** Atomically reserves every item, or throws without reserving any. */
    void reserveStock(Long orderId, List<StockItem> items);

    /** Returns false if there is no matching reservation. */
    boolean releaseStock(Long orderId);
}

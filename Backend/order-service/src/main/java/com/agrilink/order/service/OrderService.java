package com.agrilink.order.service;

import com.agrilink.order.dto.OrderRequest;
import com.agrilink.order.dto.OrderResponse;
import com.agrilink.order.entity.OrderStatus;

import java.util.List;
import java.util.UUID;

public interface OrderService {
    default OrderResponse createOrder(Long customerId, OrderRequest request) {
        return createOrder(customerId, null, request);
    }
    OrderResponse createOrder(Long customerId, UUID externalCustomerId, OrderRequest request);
    OrderResponse getOrder(Long orderId, Long customerId);
    List<OrderResponse> getCustomerOrders(Long customerId);
    default OrderResponse confirmOrder(Long orderId, Long customerId) {
        return confirmOrder(orderId, customerId, null);
    }
    OrderResponse confirmOrder(Long orderId, Long customerId, UUID externalCustomerId);
    OrderResponse cancelOrder(Long orderId, Long customerId);

    /** Internal operation: caller must authorize an MS4 delivery update before invoking. */
    OrderResponse updateDeliveryStatus(Long orderId, OrderStatus newStatus);
}

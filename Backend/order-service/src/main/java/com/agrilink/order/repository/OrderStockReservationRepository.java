package com.agrilink.order.repository;

import com.agrilink.order.entity.OrderStockReservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;

public interface OrderStockReservationRepository extends JpaRepository<OrderStockReservation, Long> {
    List<OrderStockReservation> findByOrderId(Long orderId);

    @Query("select coalesce(sum(r.quantity), 0) from OrderStockReservation r where r.offerUuid = ?1 and r.status = RESERVED")
    BigDecimal reserved(String offerUuid);
}

package com.agrilink.delivery.repository;

import com.agrilink.delivery.entity.Delivery;
import com.agrilink.delivery.enums.DeliveryStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DeliveryRepository extends JpaRepository<Delivery, UUID> {

    Optional<Delivery> findByOrderId(UUID orderId);

    boolean existsByOrderId(UUID orderId);

    List<Delivery> findByClientId(UUID clientId);

    List<Delivery> findByTransporterId(UUID transporterId);

    List<Delivery> findByStatus(DeliveryStatus status);

    long countByTransporterIdAndStatusIn(UUID transporterId, Collection<DeliveryStatus> statuses);
}

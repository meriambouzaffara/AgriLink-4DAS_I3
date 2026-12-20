package com.agrilink.order.messaging;

import com.agrilink.order.entity.Order;
import com.agrilink.order.entity.OrderStatus;
import com.agrilink.order.repository.OrderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Uses only an isolated in-memory database to exercise the actual row lock. */
@SpringBootTest
@ActiveProfiles("dev-mock")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:delivery_lock_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class DeliveryStatusConcurrencyTests {
    @Autowired OrderRepository orders;
    @Autowired DeliveryStatusHandler handler;
    @Autowired TransactionTemplate transactions;

    @Test
    void deliveryCannotReopenOrderCancelledWhileRowWasLocked() throws Exception {
        Order order = new Order();
        order.setClientId(42L);
        order.setStatut(OrderStatus.CONFIRMED);
        Long id = orders.saveAndFlush(order).getId();
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch deliveryStarted = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var cancellation = executor.submit(() -> transactions.execute(status -> {
                Order current = orders.findByIdForUpdate(id).orElseThrow();
                current.setStatut(OrderStatus.CANCELLED);
                orders.saveAndFlush(current);
                locked.countDown();
                try {
                    if (!release.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(interrupted);
                }
                return null;
            }));
            assertTrue(locked.await(5, TimeUnit.SECONDS));
            var delivery = executor.submit(() -> {
                deliveryStarted.countDown();
                handler.apply(new DeliveryStatusChangedEvent(UUID.randomUUID(), DeliveryStatusChangedEvent.TYPE,
                        UUID.randomUUID(), order.getExternalOrderId(), "DELIVERED", OffsetDateTime.now(ZoneOffset.UTC)));
            });
            assertTrue(deliveryStarted.await(5, TimeUnit.SECONDS));
            release.countDown();
            cancellation.get(5, TimeUnit.SECONDS);
            delivery.get(5, TimeUnit.SECONDS);
            assertEquals(OrderStatus.CANCELLED, orders.findById(id).orElseThrow().getStatut());
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }
}

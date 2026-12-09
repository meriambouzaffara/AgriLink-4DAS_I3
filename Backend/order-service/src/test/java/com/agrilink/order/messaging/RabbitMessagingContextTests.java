package com.agrilink.order.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Verifies the opt-in listener and exchange beans without connecting to a broker or real database. */
@SpringBootTest
@ActiveProfiles({"dev-mock", "rabbitmq"})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:rabbit_context_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.rabbitmq.listener.simple.auto-startup=false",
        "spring.rabbitmq.dynamic=false"
})
class RabbitMessagingContextTests {
    @Autowired ApplicationContext context;

    @Test
    void bothExchangesAndDeliveryListenerAreWired() {
        assertNotNull(context.getBean("orderExchange"));
        assertNotNull(context.getBean("deliveryExchange"));
        assertNotNull(context.getBean(DeliveryStatusListener.class));
    }
}

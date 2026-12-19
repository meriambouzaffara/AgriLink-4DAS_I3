package com.agrilink.delivery.service;

import com.agrilink.delivery.config.BusinessRabbitMQConfig;
import com.agrilink.delivery.dto.request.AssignTransporterRequest;
import com.agrilink.delivery.dto.request.CreateDeliveryRequest;
import com.agrilink.delivery.dto.request.UpdateDeliveryStatusRequest;
import com.agrilink.delivery.entity.Delivery;
import com.agrilink.delivery.enums.DeliveryStatus;
import com.agrilink.delivery.exception.InvalidDeliveryStatusException;
import com.agrilink.delivery.mapper.DeliveryMapper;
import com.agrilink.delivery.producer.DeliveryStatusChangedProducer;
import com.agrilink.delivery.repository.DeliveryRepository;
import com.agrilink.delivery.repository.TrackingEventRepository;
import com.agrilink.delivery.service.impl.DeliveryServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(classes = DeliveryBusinessTransactionIntegrationTest.TestConfig.class)
@TestPropertySource(properties = {
        "delivery.rabbitmq.business.enabled=true",
        "delivery.rabbitmq.business.delivery-exchange=agrilink.ms4.delivery.exchange",
        "delivery.rabbitmq.business.delivery-status-routing-key=delivery.status.changed"
})
class DeliveryBusinessTransactionIntegrationTest {

    @Configuration
    @EnableTransactionManagement
    @Import({
            DeliveryServiceImpl.class,
            DeliveryMapper.class,
            DeliveryStatusChangedProducer.class
    })
    static class TestConfig {

        @Bean
        PlatformTransactionManager transactionManager() {
            return new InMemoryPlatformTransactionManager();
        }

        @Bean
        DeliveryRepository deliveryRepository() {
            return mock(DeliveryRepository.class);
        }

        @Bean
        TrackingEventRepository trackingEventRepository() {
            return mock(TrackingEventRepository.class);
        }

        @Bean
        RabbitTemplate rabbitTemplate() {
            return mock(RabbitTemplate.class);
        }

        @Bean(name = BusinessRabbitMQConfig.BUSINESS_OBJECT_MAPPER_BEAN)
        ObjectMapper businessRabbitObjectMapper() {
            return BusinessRabbitMQConfig.createBusinessObjectMapper();
        }
    }

    static class InMemoryPlatformTransactionManager extends AbstractPlatformTransactionManager {

        private static class TxObject {
            boolean active;
            boolean rollbackOnly;
        }

        @Override
        protected Object doGetTransaction() {
            TxObject tx = new TxObject();
            tx.active = TransactionSynchronizationManager.isActualTransactionActive();
            return tx;
        }

        @Override
        protected boolean isExistingTransaction(Object transaction) {
            return ((TxObject) transaction).active;
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            ((TxObject) transaction).active = true;
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            ((TxObject) status.getTransaction()).active = false;
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            ((TxObject) status.getTransaction()).active = false;
        }

        @Override
        protected void doSetRollbackOnly(DefaultTransactionStatus status) {
            ((TxObject) status.getTransaction()).rollbackOnly = true;
        }
    }

    @Autowired
    private DeliveryService deliveryService;

    @Autowired
    private DeliveryRepository deliveryRepository;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ObjectMapper objectMapper;

    private final Map<UUID, Delivery> store = new ConcurrentHashMap<>();

    @BeforeEach
    void resetMocks() {
        reset(deliveryRepository, rabbitTemplate);
        store.clear();

        when(deliveryRepository.existsByOrderId(any())).thenAnswer(inv -> {
            UUID orderId = inv.getArgument(0);
            return store.values().stream().anyMatch(d -> orderId.equals(d.getOrderId()));
        });
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(inv -> {
            Delivery d = inv.getArgument(0);
            if (d.getId() == null) {
                d.setId(UUID.randomUUID());
            }
            store.put(d.getId(), d);
            return d;
        });
        when(deliveryRepository.findById(any())).thenAnswer(inv -> Optional.ofNullable(store.get(inv.getArgument(0))));
    }

    @Test
    void createAndLifecycleTransitions_shouldPublishAllStatusesOnlyAfterCommit() throws Exception {
        UUID orderId = UUID.fromString("7f72392a-92b4-43ef-b928-8311576b1001");
        UUID clientId = UUID.fromString("b92eaa21-f963-4934-923d-80d35f861234");
        UUID transporterId = UUID.randomUUID();

        var created = deliveryService.createDelivery(CreateDeliveryRequest.builder()
                .orderId(orderId)
                .clientId(clientId)
                .deliveryAddress("Midoun, Djerba, Tunisia")
                .expectedDeliveryDate(LocalDateTime.now().plusDays(3))
                .build());

        deliveryService.assignTransporter(created.getId(),
                AssignTransporterRequest.builder().transporterId(transporterId).build());
        deliveryService.updateDeliveryStatus(created.getId(),
                UpdateDeliveryStatusRequest.builder().status(DeliveryStatus.PICKED_UP).build());
        deliveryService.updateDeliveryStatus(created.getId(),
                UpdateDeliveryStatusRequest.builder().status(DeliveryStatus.IN_TRANSIT).build());
        deliveryService.updateDeliveryStatus(created.getId(),
                UpdateDeliveryStatusRequest.builder().status(DeliveryStatus.DELIVERED).build());

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate, times(5)).send(
                eq("agrilink.ms4.delivery.exchange"),
                eq("delivery.status.changed"),
                messageCaptor.capture()
        );

        List<String> publishedStatuses = messageCaptor.getAllValues().stream()
                .map(msg -> readStatus(msg, orderId, created.getId()))
                .toList();
        assertThat(publishedStatuses).containsExactly("PENDING", "ASSIGNED", "PICKED_UP", "IN_TRANSIT", "DELIVERED");
    }

    @Test
    void failedAndCancelledTransitions_shouldPublishTerminalEventsAfterCommit() throws Exception {
        UUID orderId1 = UUID.randomUUID();
        var d1 = deliveryService.createDelivery(CreateDeliveryRequest.builder()
                .orderId(orderId1)
                .clientId(UUID.randomUUID())
                .deliveryAddress("Sfax")
                .expectedDeliveryDate(LocalDateTime.now().plusDays(3))
                .build());
        deliveryService.updateDeliveryStatus(d1.getId(),
                UpdateDeliveryStatusRequest.builder().status(DeliveryStatus.CANCELLED).build());

        UUID orderId2 = UUID.randomUUID();
        var d2 = deliveryService.createDelivery(CreateDeliveryRequest.builder()
                .orderId(orderId2)
                .clientId(UUID.randomUUID())
                .deliveryAddress("Tunis")
                .expectedDeliveryDate(LocalDateTime.now().plusDays(3))
                .build());
        deliveryService.assignTransporter(d2.getId(),
                AssignTransporterRequest.builder().transporterId(UUID.randomUUID()).build());
        deliveryService.updateDeliveryStatus(d2.getId(),
                UpdateDeliveryStatusRequest.builder().status(DeliveryStatus.PICKED_UP).build());
        deliveryService.updateDeliveryStatus(d2.getId(),
                UpdateDeliveryStatusRequest.builder()
                        .status(DeliveryStatus.FAILED)
                        .failureReason("Destinataire absent")
                        .build());

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate, times(6)).send(
                eq("agrilink.ms4.delivery.exchange"),
                eq("delivery.status.changed"),
                captor.capture()
        );

        assertThat(objectMapper.readTree(captor.getAllValues().get(1).getBody()).get("status").asText())
                .isEqualTo("CANCELLED");
        assertThat(objectMapper.readTree(captor.getAllValues().get(5).getBody()).get("status").asText())
                .isEqualTo("FAILED");
    }

    @Test
    void rolledBackTransactionAndInvalidTransition_shouldPublishNoEvents() {
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        assertThatThrownBy(() -> txTemplate.execute(status -> {
            deliveryService.createDelivery(CreateDeliveryRequest.builder()
                    .orderId(UUID.randomUUID())
                    .clientId(UUID.randomUUID())
                    .deliveryAddress("Ariana")
                    .expectedDeliveryDate(LocalDateTime.now().plusDays(3))
                    .build());
            throw new IllegalStateException("Rollback forcé");
        })).isInstanceOf(IllegalStateException.class);

        verify(rabbitTemplate, never()).send(any(), any(), any(Message.class));

        var created = deliveryService.createDelivery(CreateDeliveryRequest.builder()
                .orderId(UUID.randomUUID())
                .clientId(UUID.randomUUID())
                .deliveryAddress("Bizerte")
                .expectedDeliveryDate(LocalDateTime.now().plusDays(3))
                .build());
        reset(rabbitTemplate);

        assertThatThrownBy(() -> deliveryService.updateDeliveryStatus(
                created.getId(),
                UpdateDeliveryStatusRequest.builder().status(DeliveryStatus.DELIVERED).build()
        )).isInstanceOf(InvalidDeliveryStatusException.class);

        verify(rabbitTemplate, never()).send(any(), any(), any(Message.class));
    }

    @Test
    void businessRabbitMQConfig_shouldBeOptInAndDeclareExpectedDurableTopology() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(BusinessRabbitMQConfig.class);

        runner.withPropertyValues("delivery.rabbitmq.business.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(BusinessRabbitMQConfig.class);
                    assertThat(context).doesNotHaveBean("ms3OrdersExchange");
                });

        runner.withPropertyValues("delivery.rabbitmq.business.enabled=true")
                .run(context -> {
                    assertThat(context).hasBean("ms3OrdersExchange");
                    assertThat(context).hasBean("orderConfirmedQueue");
                    assertThat(context).hasBean("orderConfirmedBinding");
                    assertThat(context).hasBean("ms4DeliveryExchange");
                    assertThat(context).hasBean("ms3DeliveryStatusQueue");
                    assertThat(context).hasBean("deliveryStatusChangedBinding");

                    TopicExchange ordersEx = context.getBean("ms3OrdersExchange", TopicExchange.class);
                    assertThat(ordersEx.getName()).isEqualTo("agrilink.ms3.orders.exchange");
                    assertThat(ordersEx.isDurable()).isTrue();

                    Queue orderQueue = context.getBean("orderConfirmedQueue", Queue.class);
                    assertThat(orderQueue.getName()).isEqualTo("agrilink.ms4.order-confirmed.queue");
                    assertThat(orderQueue.isDurable()).isTrue();

                    Binding inBinding = context.getBean("orderConfirmedBinding", Binding.class);
                    assertThat(inBinding.getRoutingKey()).isEqualTo("order.confirmed");

                    TopicExchange deliveryEx = context.getBean("ms4DeliveryExchange", TopicExchange.class);
                    assertThat(deliveryEx.getName()).isEqualTo("agrilink.ms4.delivery.exchange");
                    assertThat(deliveryEx.isDurable()).isTrue();

                    Queue statusQueue = context.getBean("ms3DeliveryStatusQueue", Queue.class);
                    assertThat(statusQueue.getName()).isEqualTo("agrilink.ms3.delivery-status.queue");
                    assertThat(statusQueue.isDurable()).isTrue();

                    Binding outBinding = context.getBean("deliveryStatusChangedBinding", Binding.class);
                    assertThat(outBinding.getRoutingKey()).isEqualTo("delivery.status.changed");
                });
    }

    private String readStatus(Message msg, UUID expectedOrderId, UUID expectedDeliveryId) {
        try {
            JsonNode node = objectMapper.readTree(msg.getBody());
            assertThat(node.get("orderId").asText()).isEqualTo(expectedOrderId.toString());
            assertThat(node.get("deliveryId").asText()).isEqualTo(expectedDeliveryId.toString());
            assertThat(node.get("eventType").asText()).isEqualTo("DELIVERY_STATUS_CHANGED");
            assertThat(node.get("occurredAt").asText()).endsWith("Z");
            return node.get("status").asText();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}

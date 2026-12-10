package com.agrilink.order;

import com.agrilink.order.entity.Order;
import com.agrilink.order.entity.OrderItem;
import com.agrilink.order.repository.OrderRepository;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("dev-mock")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:order_context_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class OrderServiceApplicationTests {
	@Autowired OrderRepository orders;
	@Autowired EntityManager entityManager;

	@Test
	void contextLoads() {
	}

	@Test
	@Transactional
	void externalOrderIdSurvivesReloadAndPreservesNumericKeysAndLegacyNullCustomerUuid() {
		Order first = new Order();
		first.setClientId(12L);
		first.setMontantTotal(new BigDecimal("5.000"));
		OrderItem line = new OrderItem();
		line.setProduitId(101L);
		line.setQuantite(BigDecimal.ONE);
		line.setPrixUnitaire(new BigDecimal("5.000"));
		line.setSousTotal(new BigDecimal("5.000"));
		line.setCommande(first);
		first.getLignes().add(line);
		orders.saveAndFlush(first);
		Long numericId = first.getId();
		UUID externalId = first.getExternalOrderId();
		assertNotNull(externalId);
		assertNull(first.getExternalCustomerId());
		first.initializeExternalOrderId();
		assertEquals(externalId, first.getExternalOrderId());

		Order second = new Order();
		second.setClientId(13L);
		orders.saveAndFlush(second);
		assertNotEquals(externalId, second.getExternalOrderId());
		assertNotEquals(numericId, second.getId());
		assertEquals(numericId, orders.findByExternalOrderIdForUpdate(externalId).orElseThrow().getId());

		entityManager.clear();
		Order reloaded = orders.findWithLignesById(numericId).orElseThrow();
		assertEquals(externalId, reloaded.getExternalOrderId());
		assertEquals(12L, reloaded.getClientId());
		assertNull(reloaded.getExternalCustomerId());
		assertEquals(1, reloaded.getLignes().size());
		assertEquals(numericId, reloaded.getLignes().get(0).getCommande().getId());
		reloaded.setDeliveryAddress("Adresse mise à jour");
		orders.saveAndFlush(reloaded);
		entityManager.clear();
		assertEquals(externalId, orders.findById(numericId).orElseThrow().getExternalOrderId());
	}

}

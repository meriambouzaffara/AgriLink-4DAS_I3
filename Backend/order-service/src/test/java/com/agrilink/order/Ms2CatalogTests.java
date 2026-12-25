package com.agrilink.order;

import com.agrilink.order.client.Ms2CatalogClient;
import com.agrilink.order.client.Ms2CatalogClient.*;
import com.agrilink.order.client.Ms2ProductClient;
import com.agrilink.order.entity.OrderStockReservation.Status;
import com.agrilink.order.identity.CustomerIdentityResolver;
import com.agrilink.order.repository.OrderStockReservationRepository;
import feign.FeignException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ms2;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.jpa.properties.hibernate.type.preferred_uuid_jdbc_type=BINARY",
        "spring.datasource.password=",
        "spring.sql.init.schema-locations=file:db/init/001-schema.sql,classpath:ms2-ledger.sql",
        "spring.jpa.show-sql=false"
})
@ActiveProfiles("integration-ms2")
class Ms2CatalogTests {
    @Autowired WebApplicationContext context;
    @Autowired Ms2ProductClient products;
    @Autowired OrderStockReservationRepository ledger;
    @MockitoBean Ms2CatalogClient ms2;
    @MockitoBean CustomerIdentityResolver identity;
    private final UUID offer = UUID.randomUUID(), product = UUID.randomUUID(), farmer = UUID.randomUUID();
    private final JsonMapper json = JsonMapper.builder().build();
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        when(identity.currentCustomerId(any())).thenReturn(12L);
        when(identity.currentCustomer(any())).thenCallRealMethod();
        when(ms2.offer(offer)).thenReturn(new Offer(offer, product, farmer, new BigDecimal("5.0004"),
                new BigDecimal("50"), "PUBLIEE"));
        when(ms2.product(product)).thenReturn(new Product(product, "Tomates", "LEGUME", null));
        when(ms2.harvests(product)).thenReturn(List.of(
                new Harvest(product, farmer, BigDecimal.TEN, "DISPONIBLE"),
                new Harvest(product, farmer, BigDecimal.ONE, "PARTIELLEMENT_DISPONIBLE"),
                new Harvest(product, UUID.randomUUID(), BigDecimal.TEN, "DISPONIBLE"),
                new Harvest(UUID.randomUUID(), farmer, BigDecimal.TEN, "DISPONIBLE"),
                new Harvest(product, farmer, BigDecimal.TEN, "ENDOMMAGEE")));
    }

    private long resolve(int available) throws Exception {
        String result = mvc.perform(post("/api/orders/catalog/resolve").contentType("application/json")
                        .content("{\"offerId\":\"" + offer + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.unitPrice").value(5.0))
                .andExpect(jsonPath("$.availableQuantity").value((double) available))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(result).get("produitId").asLong();
    }

    @Test
    void stableMappingAndHistoryWithoutCatalogRoundTrip() throws Exception {
        long id = resolve(11);
        assertTrue(id >= 1000);
        assertEquals(id, resolve(11));
        clearInvocations(ms2);
        for (String query : List.of("ids=" + id + ",101", "ids=101&ids=" + id)) {
            mvc.perform(get("/api/orders/catalog/references?" + query)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].offerId").value(offer.toString()))
                    .andExpect(jsonPath("$[0].name").value("Tomates"));
        }
        verifyNoInteractions(ms2);
    }

    private long create(long id, int quantity) throws Exception {
        String result = mvc.perform(post("/api/orders").contentType("application/json").content(body(id, quantity)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.statut").value("PENDING"))
                .andExpect(jsonPath("$.montantTotal").value(quantity * 5.0))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(result).get("id").asLong();
    }

    private String body(long id, int quantity) {
        return "{\"lignes\":[{\"produitId\":" + id + ",\"quantite\":" + quantity + "}]}";
    }

    @Test
    void confirmationAndCancellationPersistOnceAndRestoreStock() throws Exception {
        when(ms2.harvests(product)).thenReturn(List.of(new Harvest(product, farmer, new BigDecimal("100"), "DISPONIBLE")));
        long id = resolve(50);
        long order = create(id, 2);
        assertTrue(ledger.findByOrderId(order).isEmpty());
        for (int i = 0; i < 2; i++)
            mvc.perform(patch("/api/orders/" + order + "/confirm")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.statut").value("CONFIRMED"));
        assertEquals(Status.RESERVED, ledger.findByOrderId(order).get(0).getStatus());
        assertEquals(id, resolve(48));
        mvc.perform(post("/api/orders").contentType("application/json").content(body(id, 49)))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/orders/" + order + "/cancel")).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("CANCELLED"));
        assertTrue(products.releaseStock(order));
        var row = ledger.findByOrderId(order).get(0);
        assertEquals(Status.RELEASED, row.getStatus());
        assertNotNull(row.getReleasedAt());
        assertEquals(id, resolve(50));
    }

    @Test
    void concurrentConfirmationsCannotOversell() throws Exception {
        long id = resolve(11);
        long a = create(id, 8), b = create(id, 8);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var start = new CyclicBarrier(2);
            var results = List.of(a, b).stream().map(order -> pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return mvc.perform(patch("/api/orders/" + order + "/confirm")).andReturn().getResponse().getStatus();
            })).toList();
            assertEquals(java.util.Set.of(200, 409), java.util.Set.of(
                    results.get(0).get(10, TimeUnit.SECONDS), results.get(1).get(10, TimeUnit.SECONDS)));
            resolve(3);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void unpublishedMissingAndUnavailableAreHandled() throws Exception {
        FeignException missing = mock(FeignException.class);
        when(missing.status()).thenReturn(404);
        when(ms2.offer(offer)).thenReturn(new Offer(offer, product, farmer, BigDecimal.ONE, BigDecimal.ONE, "BROUILLON"))
                .thenThrow(missing).thenThrow(mock(FeignException.class));
        for (int code : List.of(404, 404, 503))
            mvc.perform(post("/api/orders/catalog/resolve").contentType("application/json")
                    .content("{\"offerId\":\"" + offer + "\"}")).andExpect(status().is(code));
    }
}

# MS3–MS4 RabbitMQ contract

This is the agreed wire contract. MS3 implements its producer and consumer; MS4 implements its own consumer and producer independently. Both services use JSON without a shared Java DTO or producer-specific Java type headers.

## Identifiers and responsibilities

| Field | JSON type | Owner |
|---|---|---|
| `eventId` | UUID string | Sending service; unique per event |
| `orderId` | JSON integer representing Java `Long` | MS3 |
| `customerId` | JSON integer representing Java `Long` | MS3; MS4 maps it to internal `clientId` |
| `deliveryId` | UUID string | MS4 |
| `deliveryAddress` | String | MS3 snapshots the explicit creation address or authenticated MS1 address |
| `expectedDeliveryDate` | Not sent by MS3 | Calculated by MS4 |

Both `confirmedAt` and `occurredAt` are UTC ISO 8601 strings with `Z`, such as `2026-12-09T20:30:00Z`. Numeric identifiers stay numeric; no Long-to-UUID mapping is used.

## MS3 → MS4: order confirmed

- Exchange: `agrilink.ms3.orders.exchange` — **topic**, durable, non-auto-delete.
- Routing key: `order.confirmed`.
- Queue: `agrilink.ms4.order-confirmed.queue` — durable, non-exclusive, non-auto-delete, bound with the exact routing key.
- Event type: `ORDER_CONFIRMED`.

```json
{
  "eventId": "550e8400-e29b-41d4-a716-446655440000",
  "eventType": "ORDER_CONFIRMED",
  "orderId": 125,
  "customerId": 42,
  "deliveryAddress": "Tunis, Tunisia",
  "totalAmount": 65.000,
  "confirmedAt": "2026-12-09T20:30:00Z",
  "lines": [
    { "productId": 101, "quantity": 10, "unitPrice": 5.000 },
    { "productId": 102, "quantity": 5, "unitPrice": 3.000 }
  ],
  "syntheticDemo": false
}
```

MS3 publishes once after a successful order-confirmation database commit. The old `agrilink.ms3.order-confirmed.queue` is no longer declared or bound; MS3 never deletes it. Synthetic demonstration events use `order.confirmed.demo` and a separate MS3 demo queue, so they cannot enter the agreed MS4 queue.

## MS4 → MS3: delivery status changed

- Exchange: `agrilink.ms4.delivery.exchange` — **topic**, durable, non-auto-delete. MS4 must declare compatible settings.
- Routing key: `delivery.status.changed`.
- Queue: `agrilink.ms3.delivery-status.queue` — durable, non-exclusive, non-auto-delete, bound with the exact routing key.
- Event type: `DELIVERY_STATUS_CHANGED`.

```json
{
  "eventId": "f5a21711-b324-4686-971b-45037df50a20",
  "eventType": "DELIVERY_STATUS_CHANGED",
  "deliveryId": "550e8400-e29b-41d4-a716-446655440000",
  "orderId": 125,
  "status": "IN_TRANSIT",
  "occurredAt": "2026-12-09T20:30:00Z"
}
```

| MS4 status | MS3 order status |
|---|---|
| `PENDING` | `CONFIRMED` |
| `ASSIGNED` | `IN_PREPARATION` |
| `PICKED_UP` | `SHIPPED` |
| `IN_TRANSIT` | `SHIPPED` |
| `DELIVERED` | `DELIVERED` |
| `FAILED` | No change |
| `CANCELLED` | No change |

The MS3 listener validates all fields, requires a UTC timestamp, and locks the order row in a transaction. It never creates an unknown order or advances a customer order still `PENDING`. The first accepted active delivery event binds `deliveryId` to that order; a different delivery UUID is ignored thereafter. Equivalent and lower statuses are no-ops. A later status can skip an intermediate one; `DELIVERED` and order `CANCELLED` are terminal. `FAILED` and delivery `CANCELLED` do not release stock, cancel orders or issue refunds. Event IDs are validated but are not stored in a deduplication table; status and delivery ID make repeated updates idempotent. The ordinary customer-facing transition rules remain unchanged.

## Broker and verification

RabbitMQ must be reachable on port 5672. The MS3 `rabbitmq` profile is opt-in; host, port, user and password are supplied through `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME` and `RABBITMQ_PASSWORD`. Both services must use the same broker and compatible exchange declarations. An isolated broker can be started after Docker Desktop is installed with:

```text
docker run -it --rm --name agrilink-ms3-rabbit -p 5672:5672 -p 15672:15672 rabbitmq:4-management
```

1. Start Eureka and each service's required databases and authentication dependencies. Use isolated test databases, never existing customer orders. Start MS3 from `Backend/order-service` with `mvn spring-boot:run -Dspring-boot.run.profiles=integration,integration-demo,rabbitmq`; start MS4 with its own agreed RabbitMQ configuration.
2. In RabbitMQ management (`http://localhost:15672`), check both topic exchanges, durable queues and exact bindings. Check that the old MS3 queue was not altered.
3. With an authorized MS1 customer token, create a disposable test order with a real delivery address in the isolated MS3 database, then confirm it once through the existing authenticated API. Observe one `ORDER_CONFIRMED` JSON message with numeric IDs and the selected address at MS4. Repeated confirmation must emit no second event.
4. Have MS4 create its delivery in its isolated database and send `DELIVERY_STATUS_CHANGED` events for that Long `orderId`. Read the MS3 order through the existing authenticated API after each event; verify the mapping above, replay one event, and deliver an older status afterward. Verify no rollback, duplicate advancement, stock release or order reopening. Compare event and delivery IDs in logs without logging tokens.
5. If a broker-only check is needed before MS4 is ready, use MS3's `rabbitmq-demo` profile. It sends a clearly synthetic event to a separate queue and proves only MS3-to-broker-to-MS3 consumption.

Publication occurs after the order transaction commits, but there is no transactional outbox, durable retry or broker publish confirms; a committed order can lack an event if publication fails. The listener disables requeue for rejected messages to prevent poison loops, but has no dead-letter queue or durable retry for transient consumer failures. Full bidirectional integration remains unverified until both real services and a broker run together.

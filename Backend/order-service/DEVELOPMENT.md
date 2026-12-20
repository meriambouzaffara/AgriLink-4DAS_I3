# MS3 local stock simulation

## Swagger / OpenAPI

MS3 utilise `org.springdoc:springdoc-openapi-starter-webmvc-ui:3.0.3`, série compatible avec Spring Boot 4.0.x et Spring MVC. Après démarrage, ouvrir `http://localhost:8083/swagger-ui/index.html` sous `dev-mock`, ou `http://localhost:8087/swagger-ui/index.html` sous `integration,integration-demo`. Le JSON OpenAPI est disponible sur les mêmes hôtes et ports à `/v3/api-docs`. Le port peut être changé avec `MS3_PORT` ou `MS3_INTEGRATION_PORT`.

Les cinq endpoints `/api/orders` sont documentés sous **Commandes** et **Cycle de vie**. En intégration, **Authorize → bearerAuth** utilise un JWT de client actif, vérifié par MS1 ; une requête sans jeton retourne 401. En `dev-mock` seul, **Authorize → devCustomerId** renseigne `X-Customer-Id` (par exemple `12`) pour une simulation d'identité. Ce schéma n'est pas disponible lorsque `integration` est actif et ne constitue pas une authentification de production. Les opérations `/api/dev/products` et `/api/dev/orders/{id}/status` n'apparaissent que lorsque `dev-mock` est actif. Ne pas combiner `dev-mock` et `integration` pour une exécution intégrée.

Pour vérifier sans modifier les données, ouvrir **GET /api/orders/customer/{id}** dans Swagger, saisir l'ID correspondant au jeton ou au client simulé, puis exécuter. Un tableau vide est une réponse 200 valide. POST et PATCH modifient des commandes et ne doivent être utilisés que pour un scénario de démonstration dédié. Le champ `deliveryAddress` est facultatif à la création ; il est enregistré comme instantané de livraison mais n'apparaît pas dans `OrderResponse`.

## UUID externes et migration MS4

MS3 conserve ses clés et routes numériques (`Order.id`, `Order.clientId`, `commande_id`). `externalOrderId` est généré une seule fois à la création et conservé dans `external_order_id BINARY(16)`, unique et non nul. `externalCustomerId` vient uniquement du `keycloakId` UUID d'un profil `CLIENT` actif confirmé par MS1 ; sa colonne `external_customer_id BINARY(16)` reste nullable pour les commandes héritées ou locales. `OrderResponse` ajoute `externalOrderId` sans changer `id` ou `clientId`. MS4 utilise l'UUID externe de commande pour ses recherches, jamais l'ID numérique de MS3.

Le script [db/migration/2026-12-10-external-uuid.sql](db/migration/2026-12-10-external-uuid.sql) est **manuel**. Il a été appliqué à la base **locale** `agrilink_orders` le 10/12/2026 après une sauvegarde SQL vérifiée par restauration isolée. Les 13 commandes et 24 lignes, ainsi que tous leurs champs historiques, ont été comparés ligne par ligne sans différence. Pour toute autre base, sauvegarder, relever les résultats de [db/migration/verify-external-uuid.sql](db/migration/verify-external-uuid.sql), exécuter le script sur la base visée, puis refaire ces contrôles et [les vérifications UUID](db/migration/verify-external-uuid-after.sql). Le script est rejouable sans remplacer d'UUID existant. MariaDB peut committer chaque DDL implicitement : ne pas supposer qu'un rollback annule une migration partielle. `ddl-auto=validate` exige une migration réussie avant le démarrage de cette version. Une base d'essai héritée distincte se crée avec `db/migration/legacy-fixture-test.sql` ; ne pas lancer ce fichier sur la base habituelle.

Une confirmation réelle avec `rabbitmq` exige l'UUID client vérifié, l'UUID de commande stocké et une adresse imprimable de 1 à 255 caractères **avant** la réservation du stock. Une commande ancienne sans UUID client peut être enrichie par son propriétaire numérique après validation MS1. Une adresse héritée absente ou trop longue est conservée, mais sa confirmation destinée à MS4 est refusée sans troncature. Une confirmation locale `dev-mock` sans `rabbitmq` fonctionne toujours sans MS1. Ne pas combiner `dev-mock` et `integration` pour simuler une identité intégrée.

Start locally with `mvn spring-boot:run -Dspring-boot.run.profiles=dev-mock`.
Without `dev-mock` or the explicit `integration-demo` profile, no `ProductClient` bean is configured; startup intentionally fails until an MS2 integration is supplied. No MS2 HTTP contract has been confirmed.

## Infrastructure demonstration

Requires the existing `agrilink_orders` MariaDB database on port 3306. Run these commands from the indicated directories:

| Directory | Command | Port |
|---|---|---:|
| `Backend/order-service` | `mvn spring-boot:run -Dspring-boot.run.profiles=dev-mock` | 8083 |
| `Backend/Eureka` | `mvn spring-boot:run` | 8761 |
| `Backend/order-service` | `mvn spring-boot:run -Dspring-boot.run.profiles=integration,integration-demo` | 8087 |
| `Backend/api-gateway` | `mvn spring-boot:run -Dspring-boot.run.arguments=--spring.config.additional-location=file:../order-service/gateway-ms3-local.yaml` | 9000 |

Use the standalone command separately from the integrated demonstration: MS1 already uses port 8083. The integrated port can be overridden with `MS3_INTEGRATION_PORT`; the standalone port with `MS3_PORT`; and the Eureka URL with `EUREKA_URL`. The Gateway loads the MS3 route from `gateway-ms3-local.yaml` in addition to its existing Java routes, without changing the team project.

`integration-demo` enables only the in-memory fictional product client, so MS3 can demonstrate Eureka registration and Gateway forwarding. It does not enable the simulated customer header, development product endpoints, or development CORS. Do not use it as a production profile.

### MS1 customer identity through OpenFeign

In `integration`, MS3 uses `@FeignClient(name = "user-management-service")` with Eureka discovery to call `GET /api/ms1/users/me`. It forwards the caller's original `Authorization: Bearer <JWT>` header, requires MS1's `userRole=CLIENT`, `status=ACTIVE` and a positive Long `id`, then uses that ID for the existing order ownership checks. The authenticated `keycloakId` is parsed as a canonical UUID for MS4; a missing or malformed value cannot authorize a real delivery event. MS1 authentication failures return 401; an unavailable MS1 returns 503. `X-Customer-Id` never authenticates a request in this mode. Connect and read timeouts default to 3 and 5 seconds and can be overridden with `FEIGN_CONNECT_TIMEOUT` and `FEIGN_READ_TIMEOUT`.

For a live demonstration, start the existing Eureka server, then MS1 (`mvn spring-boot:run` from `Backend/user-management-service`), MS3 with `integration,integration-demo`, and the Gateway with the local route file above. MS1 needs its separate H2 profile database, a reachable Keycloak issuer at `KEYCLOAK_ISSUER_URI` (default `http://localhost:8081/realms/agrilink`), and its configured Keycloak administration client settings. Use an existing authorized CLIENT JWT; do not put it in source or logs. Make read-only requests such as `GET http://localhost:9000/api/orders/customer/<MS1 profile id>` with that bearer header, then compare the profile returned by MS1's `/api/ms1/users/me`. Without a token, MS3 returns 401; without a reachable registered MS1, it returns 503. Real MS2 stock calls and live MS4 messaging verification remain pending.

### RabbitMQ order confirmation events

MS3 uses `spring-boot-starter-amqp` and `RabbitTemplate`. Messaging is **off** by default, so standalone `dev-mock` needs no broker. Add the `rabbitmq` profile to enable it: `mvn spring-boot:run -Dspring-boot.run.profiles=integration,integration-demo,rabbitmq`. RabbitMQ must be reachable on port 5672; `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, and `RABBITMQ_PASSWORD` override the local defaults. Do not put non-development credentials in this repository.

The durable topic exchange is `agrilink.ms3.orders.exchange`. Real confirmations use routing key `order.confirmed` and the agreed durable MS4 queue `agrilink.ms4.order-confirmed.queue`. The old `agrilink.ms3.order-confirmed.queue` is neither declared nor deleted by current MS3 code. The JSON `OrderConfirmedEvent` contains a unique UUID event ID, `ORDER_CONFIRMED` type, persistent UUID `externalOrderId` as `orderId`, verified MS1 UUID `externalCustomerId` as `customerId`, an order-specific delivery address, total amount, UTC confirmation timestamp, order lines (Long product ID, quantity, unit price), and `syntheticDemo=false`. It carries no token or password. After a first successful transition to `CONFIRMED`, MS3 registers publication for **after database commit**. Failed or repeated confirmations do not schedule an event, and rollback prevents publication. If RabbitMQ publication throws after commit, MS3 logs the event and order IDs; the committed order cannot be rolled back. There is no outbox, durable retry or broker-confirm tracking, so delivery is not guaranteed.

Order creation accepts optional `deliveryAddress` (1–500 printable characters in local mode). If omitted in `integration`, the authenticated MS1 `UserResponse.address` is used once as a snapshot; `dev-mock` keeps accepting its existing addressless request without `rabbitmq`. With `rabbitmq` enabled, the address must be present and at most 255 characters. Existing `delivery_address` and `delivery_id` values are preserved. The existing Angular cart currently sends no address; a future address-selection UI requires separate team authorization.

MS3 listens on durable `agrilink.ms3.delivery-status.queue`, bound to durable topic exchange `agrilink.ms4.delivery.exchange` with `delivery.status.changed`. The listener validates the agreed JSON, locks the existing order row, binds the first accepted delivery UUID, and applies monotonic status mapping. Invalid payloads are rejected without requeue; there is no dead-letter queue. See [MS3-MS4-CONTRACT.md](MS3-MS4-CONTRACT.md) for exact payloads, mapping and verification steps.

For a local broker, install and start Docker Desktop first, then use the RabbitMQ project's demonstration command: `docker run -it --rm --name agrilink-ms3-rabbit -p 5672:5672 -p 15672:15672 rabbitmq:4-management`. Do not start a second broker if these ports already belong to a shared instance. For an isolated demonstration, run `mvn spring-boot:run -Dspring-boot.run.profiles=integration,integration-demo,rabbitmq,rabbitmq-demo` from `Backend/order-service` after Eureka, MariaDB, and RabbitMQ are available. This explicitly enabled runner publishes one synthetic event without touching an order row. Its separate routing key `order.confirmed.demo` and queue `agrilink.ms3.order-confirmed.demo.queue` prevent synthetic messages from creating real MS4 deliveries. Match the logged event ID, order ID, customer ID, and line count at publication and receipt. This MS3-only demonstration does not prove live MS4 integration.

| ID | Fictional product | Unit price (TND) | Initial stock (kg) |
|---|---|---:|---:|
| 101 | Tomates | 5.000 | 100.000 |
| 102 | Pommes de terre | 3.000 | 150.000 |
| 103 | Carottes | 2.500 | 80.000 |
| 104 | Oignons | 4.000 | 120.000 |
| 105 | Pommes | 6.000 | 60.000 |

Mock stock and reservation records are in memory and reset on restart. A persisted confirmed order whose reservation disappeared after restart cannot be cancelled through the mock: release returns false and the order stays confirmed, preventing an artificial stock increase.

Orders start `PENDING`. Creation checks aggregate availability but does not reserve. Confirmation reserves all lines under a database order-row lock, then changes status. Cancellation releases a matching reservation only for `CONFIRMED`; `PENDING` cancellation releases nothing. Cancellation after preparation begins is rejected. This cancellation policy awaits team confirmation.

Amounts use `DECIMAL(15,3)` with `HALF_UP` on each subtotal. Overflow is rejected. Unit prices are captured when the order is created.

For this local mock, a failed local confirmation transaction releases its reservation, and a failed cancellation transaction attempts to restore it. These compensations are best effort. A real MS2 integration needs an agreed idempotent reservation protocol, failure recovery, and a distributed consistency strategy. MS4 delivery updates also need caller authorization before a production endpoint is exposed.

## REST API demonstration

Run from this directory: `mvn spring-boot:run -Dspring-boot.run.profiles=dev-mock`.
The `dev-mock` profile is required for the in-memory product client, simulated customer identity, product catalog endpoint, delivery simulation endpoint, and local CORS policy. No real MS1 authentication, MS2 HTTP integration, or MS4 authorization is implemented.

Customer requests require `X-Customer-Id: 12`. This header is **only a development simulation, not authentication**. Missing IDs return 401; malformed or non-positive IDs return 400. Outside `dev-mock`, the header never authorizes a customer request. The order body never accepts a customer ID as identity. The service checks ownership on individual order operations; another customer's history returns 404.

| Method | Endpoint | Result |
|---|---|---|
| POST | `/api/orders` | 201, order JSON, `Location: /api/orders/{id}` |
| GET | `/api/orders/{id}` | 200, owned order JSON |
| GET | `/api/orders/customer/{id}` | 200, newest-first JSON array |
| PATCH | `/api/orders/{id}/confirm` | 200, confirmed order JSON |
| PATCH | `/api/orders/{id}/cancel` | 200, cancelled order JSON |
| GET | `/api/dev/products` | 200, current mock product list; development only |
| PATCH | `/api/dev/orders/{id}/status` | 200, simulated delivery update; development only |

Create request example:

```http
POST /api/orders
Content-Type: application/json
X-Customer-Id: 12

{"lignes":[{"produitId":101,"quantite":10},{"produitId":102,"quantite":5}]}
```

The response has numeric `id` and `clientId`, `dateCommande`, `montantTotal` (65.000 TND), `statut` (`PENDING`), `lignes` with `id`, `produitId`, `quantite`, `prixUnitaire`, and `sousTotal`, and the additive UUID `externalOrderId`. It does not expose `externalCustomerId`. The creation response also supplies a `Location` header. Error responses contain `timestamp`, `status`, `error`, `message`, `path`, and `fieldErrors`. Use [requests.http](requests.http) in IntelliJ to run the full workflow with generated IDs.

Example creation response (IDs and timestamp vary):

```json
{
  "id": 1,
  "clientId": 12,
  "dateCommande": "2026-11-26T12:00:00",
  "montantTotal": 65.000,
  "statut": "PENDING",
  "externalOrderId": "7f72392a-92b4-43ef-b928-8311576b1001",
  "lignes": [
    {"id": 1, "produitId": 101, "quantite": 10.000, "prixUnitaire": 5.000, "sousTotal": 50.000},
    {"id": 2, "produitId": 102, "quantite": 5.000, "prixUnitaire": 3.000, "sousTotal": 15.000}
  ]
}
```

Delivery simulation accepts `{"statut":"IN_PREPARATION"}`, then `SHIPPED`, then `DELIVERED`, only after confirmation. It is an open local demonstration endpoint under `dev-mock`; do not expose this profile outside a trusted local environment.

Development CORS allows `http://localhost:5173` and `http://localhost:4200` by default, with GET, POST, PATCH, OPTIONS and `Content-Type`, `X-Customer-Id` headers. Credentials are disabled. Override the comma-separated `agrilink.dev.allowed-origins` property to list other trusted local origins. No production CORS policy is configured.

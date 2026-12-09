# MS3 local stock simulation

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

In `integration`, MS3 uses `@FeignClient(name = "user-management-service")` with Eureka discovery to call `GET /api/ms1/users/me`. It forwards the caller's original `Authorization: Bearer <JWT>` header, requires MS1's `userRole=CLIENT`, `status=ACTIVE` and a positive Long `id`, then uses that ID for the existing order ownership checks. MS1 authentication failures return 401; an unavailable MS1 returns 503. `X-Customer-Id` never authenticates a request in this mode. Connect and read timeouts default to 3 and 5 seconds and can be overridden with `FEIGN_CONNECT_TIMEOUT` and `FEIGN_READ_TIMEOUT`.

For a live demonstration, start the existing Eureka server, then MS1 (`mvn spring-boot:run` from `Backend/user-management-service`), MS3 with `integration,integration-demo`, and the Gateway with the local route file above. MS1 needs its separate H2 profile database, a reachable Keycloak issuer at `KEYCLOAK_ISSUER_URI` (default `http://localhost:8081/realms/agrilink`), and its configured Keycloak administration client settings. Use an existing authorized CLIENT JWT; do not put it in source or logs. Make read-only requests such as `GET http://localhost:9000/api/orders/customer/<MS1 profile id>` with that bearer header, then compare the profile returned by MS1's `/api/ms1/users/me`. Without a token, MS3 returns 401; without a reachable registered MS1, it returns 503. MS2 stock calls and MS4 events remain unimplemented.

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

The response has `id`, `clientId`, `dateCommande`, `montantTotal` (65.000 TND), `statut` (`PENDING`), and `lignes` with `id`, `produitId`, `quantite`, `prixUnitaire`, and `sousTotal`. The creation response also supplies a `Location` header. Error responses contain `timestamp`, `status`, `error`, `message`, `path`, and `fieldErrors`. Use [requests.http](requests.http) in IntelliJ to run the full workflow with generated IDs.

Example creation response (IDs and timestamp vary):

```json
{
  "id": 1,
  "clientId": 12,
  "dateCommande": "2026-11-26T12:00:00",
  "montantTotal": 65.000,
  "statut": "PENDING",
  "lignes": [
    {"id": 1, "produitId": 101, "quantite": 10.000, "prixUnitaire": 5.000, "sousTotal": 50.000},
    {"id": 2, "produitId": 102, "quantite": 5.000, "prixUnitaire": 3.000, "sousTotal": 15.000}
  ]
}
```

Delivery simulation accepts `{"statut":"IN_PREPARATION"}`, then `SHIPPED`, then `DELIVERED`, only after confirmation. It is an open local demonstration endpoint under `dev-mock`; do not expose this profile outside a trusted local environment.

Development CORS allows `http://localhost:5173` and `http://localhost:4200` by default, with GET, POST, PATCH, OPTIONS and `Content-Type`, `X-Customer-Id` headers. Credentials are disabled. Override the comma-separated `agrilink.dev.allowed-origins` property to list other trusted local origins. No production CORS policy is configured.

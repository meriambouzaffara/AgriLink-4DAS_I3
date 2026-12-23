# MS4 — Delivery Management

## Présentation
Microservice responsable de l'organisation, de l'affectation et du suivi des livraisons.

## Fonctionnalités
- Créer une livraison pour une commande confirmée.
- Affecter un transporteur à une livraison.
- Enregistrer l'adresse de livraison et la date prévue.
- Modifier le statut de la livraison.
- Consulter l'historique des changements de statut.
- Confirmer la réception de la commande.

## Entités principales
| Entité | Description |
|---|---|
| `Livraison` | Dossier de livraison associé à une commande : adresse, transporteur, date prévue et statut. |
| `TrackingEvent` | Événement de suivi conservant l'évolution du statut, la date et les informations associées. |

## Cycle de vie d'une livraison
- Statuts principaux : `PENDING` → `ASSIGNED` → `PICKED_UP` → `IN_TRANSIT` → `DELIVERED`.
- Autres statuts possibles : `FAILED`, `CANCELLED`.

## API REST exposées (MS4)
| Méthode | Endpoint | Description |
|---|---|---|
| POST | `/api/ms4/deliveries` | Créer une livraison. |
| GET | `/api/ms4/deliveries/{id}` | Consulter une livraison (`UUID`). |
| GET | `/api/ms4/deliveries/order/{orderId}` | Consulter la livraison d'une commande (`UUID`). |
| PATCH | `/api/ms4/deliveries/{id}/assign` | Affecter un transporteur (`UUID`). |
| PATCH | `/api/ms4/deliveries/{id}/status` | Modifier le statut. |
| GET | `/api/ms4/deliveries/{id}/tracking` | Consulter l'historique de suivi. |

## Interactions & Conventions d'identifiants
- **Identifiants MS4 (`UUID`) :** `id` (`deliveryId`), `orderId` (UUID externe persistant transmis par MS3), `clientId` (UUID sujet Keycloak issu de MS1), `transporterId` (UUID Keycloak issu de MS1).
- **MS3 ↔ MS4 (RabbitMQ asynchrone) :** voir la documentation complète dans [MS3-MS4-CONTRACT.md](./MS3-MS4-CONTRACT.md).
- **API Gateway :** route `/api/ms4/**` vers `http://localhost:8084` ; Swagger UI disponible sur `http://localhost:8084/swagger-ui/index.html`.

## Données
Base : **MySQL** (`delivery_db`, `spring.jpa.hibernate.ddl-auto=update`).

## Technologies
- Java 21, Spring Boot 3.3.0, Spring Cloud 2023.0.2 (Eureka Client), Springdoc OpenAPI 2.6.0, Spring AMQP (RabbitMQ), MySQL.

## Configuration et lancement
- Variables MySQL requises : `DB_USERNAME`, `DB_PASSWORD` (optionnels : `DB_HOST=localhost`, `DB_PORT=3306`, `DB_NAME=delivery_db`).
- Variables RabbitMQ (optionnelles) : `RABBITMQ_HOST=localhost`, `RABBITMQ_PORT=5672`, `RABBITMQ_USERNAME=guest`, `RABBITMQ_PASSWORD=guest`.
- **Intégration RabbitMQ métier (opt-in) :** désactivée par défaut (`delivery.rabbitmq.business.enabled=false`) afin de préserver le développement autonome et le test technique isolé `deliveryTestQueue`. Activer avec `--delivery.rabbitmq.business.enabled=true` (ou variable d'environnement `DELIVERY_RABBITMQ_BUSINESS_ENABLED=true`).
- **Date prévue par défaut (RabbitMQ) :** `delivery.expected-delivery.default-days=3`, `delivery.expected-delivery.timezone=UTC`.

## Responsable
Maissa


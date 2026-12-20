# MS3 — Gestion des commandes | Suivi individuel de Khaled

## Présentation et responsabilités

MS3 gère la création, la confirmation, l'annulation et le suivi des commandes AgriLink. Il calcule et fige les prix, réserve le stock à la confirmation, protège l'accès aux commandes du client et reçoit les états de livraison. Les identifiants internes de commande, client et produit restent des `Long`. Une référence UUID permanente par commande et un UUID client issu de MS1 servent exclusivement à la communication MS4.

## Fonctionnalités réalisées

| Fonction | Réalisation |
|---|---|
| Commandes | Création multiligne, validation des quantités et montants, prix figés, consultation et historique par client. |
| Confirmation | Réservation du stock, verrou de ligne, transition `PENDING → CONFIRMED`, compensation locale en cas d'échec. |
| Annulation | Contrôle des transitions et libération d'une réservation existante. |
| Livraison | Adresse figée à la création ; réception des événements MS4 avec progression monotone des statuts. |

API : `POST /api/orders`, `GET /api/orders/{id}`, `GET /api/orders/customer/{id}`, `PATCH /api/orders/{id}/confirm` et `PATCH /api/orders/{id}/cancel`.

## Swagger / OpenAPI

La documentation interactive est disponible sur `http://localhost:8083/swagger-ui/index.html` en mode autonome `dev-mock` et sur `http://localhost:8087/swagger-ui/index.html` en mode intégré. Les spécifications JSON correspondantes sont `http://localhost:8083/v3/api-docs` et `http://localhost:8087/v3/api-docs`. Springdoc OpenAPI **3.0.3** documente les cinq opérations métier, leurs corps, réponses, erreurs et statuts.

En mode intégré, cliquer sur **Authorize** et saisir le JWT d'un client `CLIENT` actif dans le schéma `bearerAuth` ; MS3 transmet le Bearer à MS1 pour vérifier l'identité. En mode autonome `dev-mock`, utiliser `devCustomerId` avec l'identifiant numérique du client (par exemple `12`) ; l'en-tête `X-Customer-Id` est une simulation locale. Les routes `/api/dev/**` sont visibles seulement avec `dev-mock` et absentes en intégration. Pour une vérification sans mutation, utiliser `GET /api/orders/customer/{id}` avec l'identifiant du client authentifié. Ne pas lancer POST ou PATCH sur des commandes existantes pendant une simple inspection.

## Architecture et technologies

Java 17, Spring Boot 4.0.10, Spring Cloud 2025.1.5, Spring Data JPA, OpenFeign, Eureka Client, Spring AMQP/RabbitMQ et MariaDB. MS3 sépare contrôleurs REST, DTO, logique métier, entités, dépôts, résolution d'identité et messagerie.

```mermaid
flowchart LR
    Client --> Gateway[API Gateway :9000] --> MS3[MS3 :8087]
    MS3 -- OpenFeign/Eureka --> MS1[MS1 utilisateurs]
    MS3 -- ORDER_CONFIRMED --> RabbitMQ[(RabbitMQ :5672)]
    RabbitMQ -- DELIVERY_STATUS_CHANGED --> MS3
    MS3 --> DB[(MariaDB)]
```

**Eureka :** `order-service` a été vérifié `UP` sur le port intégré **8087**, via le serveur commun **8761**. **API Gateway :** le routage local `/api/orders` et `/api/orders/**` via **9000** a été vérifié avec `gateway-ms3-local.yaml`, sans modifier le projet partagé.

## Communication synchrone avec MS1

`@FeignClient(name = "user-management-service")` appelle `GET /api/ms1/users/me` par découverte Eureka et transmet l'en-tête `Authorization: Bearer`. MS3 exige un profil `CLIENT` actif, utilise son identifiant `Long` pour contrôler la propriété des commandes et peut employer son champ `address` comme adresse de livraison par défaut. Son `keycloakId` est analysé comme UUID pour les événements MS4 ; une valeur absente ou invalide bloque la confirmation destinée à MS4. En mode intégré, `X-Customer-Id` n'authentifie jamais le client. Les tests Feign simulés passent ; l'appel réel avec Keycloak et un jeton autorisé reste à vérifier.

## Communication asynchrone avec MS4

| Sens | Rôle de MS3 | Contrat |
|---|---|---|
| MS3 → MS4 | Producteur `RabbitTemplate` après commit | `ORDER_CONFIRMED` ; exchange `agrilink.ms3.orders.exchange`, clé `order.confirmed`, queue `agrilink.ms4.order-confirmed.queue`. |
| MS4 → MS3 | Listener et service transactionnel | `DELIVERY_STATUS_CHANGED` ; exchange `agrilink.ms4.delivery.exchange`, clé `delivery.status.changed`, queue `agrilink.ms3.delivery-status.queue`. |

Les deux messages utilisent `orderId` comme UUID `externalOrderId`, et l'événement sortant utilise `customerId` comme UUID `externalCustomerId` vérifié par MS1. Les routes MS3, l'historique et Angular continuent à utiliser les IDs numériques. Le nouveau champ de réponse `externalOrderId` permet une recherche future dans MS4 ; `externalCustomerId` n'est pas exposé dans la réponse. Les anciens messages à IDs numériques sont incompatibles et exigent une coupure coordonnée, sans purge automatique des queues.

Les événements JSON contiennent les identifiants convenus, l'adresse de livraison pour la confirmation et des horodatages UTC. Correspondance des statuts : `PENDING → CONFIRMED`, `ASSIGNED → IN_PREPARATION`, `PICKED_UP`/`IN_TRANSIT → SHIPPED`, `DELIVERED → DELIVERED` ; `FAILED` et `CANCELLED` ne modifient pas la commande. Verrouillage, `deliveryId` et ordre monotone limitent les doublons et événements tardifs. Le consommateur de démonstration est propre à MS3 et ne représente pas MS4. Voir [MS3-MS4-CONTRACT.md](MS3-MS4-CONTRACT.md).

## Données et entités

| Table / entité | Structure principale |
|---|---|
| `commande` / `Order` | `id` et `client_id` `BIGINT`, `external_order_id` UUID binaire unique et obligatoire, `external_customer_id` UUID binaire nullable, date, total `DECIMAL(15,3)`, statut, `delivery_address` nullable (500 caractères historiques), `delivery_id` nullable (UUID binaire). |
| `ligne_commande` / `OrderItem` | Référence à la commande, `produitId`, quantité, prix unitaire et sous-total. |

La base habituelle est MariaDB `agrilink_orders` sur **3306**. Avant cette adaptation UUID, elle contenait 13 commandes et 24 lignes. La migration locale du 10/12/2026 a conservé ces 37 enregistrements et tous leurs champs historiques. Les colonnes de livraison existantes restent inchangées.

La migration UUID explicite est [db/migration/2026-12-10-external-uuid.sql](db/migration/2026-12-10-external-uuid.sql), avec [contrôles avant/après](db/migration/verify-external-uuid.sql) et [contrôles UUID après](db/migration/verify-external-uuid-after.sql). Elle a été testée sur une base héritée isolée, puis appliquée à la base **locale** `agrilink_orders` après une sauvegarde SQL vérifiée par restauration isolée. Les 13 UUID de commande sont uniques et non nuls ; les UUID clients historiques restent nuls sans preuve MS1. Hibernate utilise désormais `ddl-auto=validate`. Pour toute autre base, sauvegarder et exécuter explicitement la migration avant de démarrer cette version. Les DDL MariaDB impliquent des commits.

## Lancement et profils

Lancer chaque commande depuis le dossier indiqué, avec MariaDB actif. `rabbitmq` active la messagerie ; sans ce profil, `dev-mock` n'a pas besoin du broker.

| Dossier | Commande | Port |
|---|---|---:|
| `Backend/order-service` | `mvn spring-boot:run -Dspring-boot.run.profiles=dev-mock` | 8083 |
| `Backend/Eureka` | `mvn spring-boot:run` | 8761 |
| `Backend/order-service` | `mvn spring-boot:run -Dspring-boot.run.profiles=integration,integration-demo,rabbitmq` | 8087 |
| `Backend/order-service` (démo synthétique) | `mvn spring-boot:run -Dspring-boot.run.profiles=integration,integration-demo,rabbitmq,rabbitmq-demo` | 8087 |
| `Backend/api-gateway` | `mvn spring-boot:run -Dspring-boot.run.arguments=--spring.config.additional-location=file:../order-service/gateway-ms3-local.yaml` | 9000 |

`dev-mock` simule l'identité et les produits ; `integration-demo` simule uniquement les produits. RabbitMQ utilise **5672** (console de gestion : **15672**). La démonstration synthétique reste sur sa route et sa queue propres ; elle ne crée aucune vraie livraison. Le test conjoint avec le MS4 réel reste à effectuer. Détails : [DEVELOPMENT.md](DEVELOPMENT.md).

## Suivi individuel — étapes et commits

| Date | Réalisation | Commits |
|---|---|---|
| 26/11/2026 | Initialisation, entités, DTO et exceptions | `b08960e`, `4abe9b2`, `5fb4251` |
| 26/11/2026 | Logique métier, stock simulé, API REST et tests | `7588056`, `7dd25fb` |
| 09/12/2026 | CORS, Eureka et route Gateway locale | `3bbec31`, `8fc9838` |
| 09/12/2026 | Identité MS1 via OpenFeign | `e14b979` |
| 09/12/2026 | Producteur RabbitMQ et contrat bidirectionnel MS3–MS4 | `0542cb8`, `bd1115b` |

## Limites actuelles

L'échange authentifié avec un MS1 réel attend Keycloak et un jeton autorisé. Le test conjoint avec le vrai MS4 reste à faire, malgré la démonstration MS3 → broker → consommateur MS3 réussie. MS2 n'est pas connecté : les produits des profils de démonstration sont fictifs et en mémoire. La route Gateway est une configuration locale additionnelle. L'envoi RabbitMQ est **best effort** après commit, sans outbox ni garantie de livraison. Voir [DEVELOPMENT.md](DEVELOPMENT.md) et [MS3-MS4-CONTRACT.md](MS3-MS4-CONTRACT.md).

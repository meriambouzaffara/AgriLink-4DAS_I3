# Contrat RabbitMQ MS3–MS4 — UUID externes

Ce document décrit le contrat approuvé pour les deux services. MS3 implémente son producteur et son consommateur ; MS4 implémente séparément son consommateur métier et son producteur. Les messages sont des objets JSON `application/json` sans dépendance aux classes Java ni en-têtes `_TypeId_`. **L'intégration de bout en bout reste à tester avec les deux services réels.**

## Identifiants

| Champ | Type JSON | Source et rôle |
|---|---|---|
| `eventId` | chaîne UUID | Service émetteur, unique par événement. |
| `orderId` | chaîne UUID | `Order.externalOrderId`, référence MS4 permanente, unique et distincte de `Order.id: Long`. |
| `customerId` | chaîne UUID | `Order.externalCustomerId`, tirée du `keycloakId` du profil MS1 authentifié ; MS4 la stocke comme `clientId`. |
| `deliveryId` | chaîne UUID | Identifiant de la livraison créé par MS4 ; MS3 le conserve dans `Order.deliveryId`. |

MS3 conserve `Order.id`, `Order.clientId` et `ligne_commande.commande_id` en `Long` pour ses routes, l'historique, la propriété des commandes et Angular. Aucun UUID client n'est calculé à partir d'un identifiant numérique. Un client sans `keycloakId` UUID valide ne peut pas déclencher une confirmation destinée à MS4. Les anciennes commandes peuvent garder `externalCustomerId` nul ; leur propriétaire peut l'enrichir avec son identité MS1 vérifiée lors d'une nouvelle confirmation. La migration ne publie aucun ancien ordre confirmé.

L'adresse de livraison réelle doit contenir 1 à 255 caractères imprimables ; MS3 la contrôle avant réservation du stock. Les valeurs historiques plus longues sont conservées, sans troncature. MS4 calcule `expectedDeliveryDate` en UTC avec une valeur par défaut configurable de trois jours ; MS3 ne transmet pas ce champ. `confirmedAt` et `occurredAt` sont des chaînes ISO-8601 UTC avec `Z`.

## MS3 → MS4 : commande confirmée

- Exchange `agrilink.ms3.orders.exchange` : topic, durable, non auto-supprimé.
- Clé `order.confirmed` ; queue `agrilink.ms4.order-confirmed.queue` durable.
- Type d'événement `ORDER_CONFIRMED`.

```json
{
  "eventId": "3b7815e4-3e91-4fd8-82ac-2f0677c28d01",
  "eventType": "ORDER_CONFIRMED",
  "orderId": "7f72392a-92b4-43ef-b928-8311576b1001",
  "customerId": "b92eaa21-f963-4934-923d-80d35f861234",
  "deliveryAddress": "Midoun, Djerba, Tunisia",
  "totalAmount": 65.000,
  "confirmedAt": "2026-12-10T12:00:00Z",
  "lines": [{"productId": 101, "quantity": 10, "unitPrice": 5.000}],
  "syntheticDemo": false
}
```

MS3 publie après le commit d'une première confirmation réussie. Un doublon de confirmation ne programme pas de nouvel événement. `rabbitmq` active la messagerie ; sans ce profil, la commande locale peut être confirmée sans broker. La publication après commit reste **best effort** : sans outbox, accusé de publication ou reprise durable, un ordre confirmé peut manquer d'événement si le broker échoue. Les événements `syntheticDemo=true` utilisent uniquement `order.confirmed.demo` et la queue `agrilink.ms3.order-confirmed.demo.queue` ; ils ne doivent jamais créer de livraison métier dans MS4.

## MS4 → MS3 : état de livraison

- Exchange `agrilink.ms4.delivery.exchange` : topic, durable, non auto-supprimé.
- Clé `delivery.status.changed` ; queue `agrilink.ms3.delivery-status.queue` durable.
- Type d'événement `DELIVERY_STATUS_CHANGED`.

```json
{
  "eventId": "47cb3ca7-25a3-4c23-a337-04b0caba1002",
  "eventType": "DELIVERY_STATUS_CHANGED",
  "deliveryId": "30f55bed-42d5-4fb5-a1e2-ba399bb71003",
  "orderId": "7f72392a-92b4-43ef-b928-8311576b1001",
  "status": "ASSIGNED",
  "occurredAt": "2026-12-10T12:30:00Z"
}
```

| Statut MS4 | Statut MS3 |
|---|---|
| `PENDING` | `CONFIRMED`, avec association du `deliveryId` même si le statut ne change pas. |
| `ASSIGNED` | `IN_PREPARATION` |
| `PICKED_UP`, `IN_TRANSIT` | `SHIPPED` |
| `DELIVERED` | `DELIVERED` |
| `FAILED`, `CANCELLED` | Aucun changement automatique du statut, du stock ou des remboursements. |

MS3 valide les champs, trouve la commande par `externalOrderId` et verrouille sa ligne. Un événement inconnu ou invalide est ignoré ; un autre `deliveryId` est refusé après la première association. Les répétitions et événements tardifs ne régressent pas le statut ; une commande MS3 `PENDING`, `CANCELLED` ou `DELIVERED` n'est pas rouverte. Les identifiants d'événement ne sont pas conservés dans une table de déduplication : l'idempotence repose sur le statut monotone et le `deliveryId`. Le listener est configuré sans remise en queue infinie des messages rejetés, mais il n'a pas de queue de lettres mortes. `FAILED` et `CANCELLED` exigent un traitement métier séparé si un remboursement ou une libération du stock est voulu.

## Migration, coupure et essais

La migration [db/migration/2026-12-10-external-uuid.sql](db/migration/2026-12-10-external-uuid.sql) a été appliquée à la base **locale** `agrilink_orders` le 10/12/2026 après sauvegarde et restauration de contrôle isolée. Elle ajoute deux colonnes `BINARY(16)`, remplit une fois les UUID de commande manquants, impose leur unicité et non-nullité, et laisse les UUID clients inconnus à `NULL`. Elle est rejouable sans écraser un UUID existant. Pour toute autre base, une sauvegarde et des contrôles avant/après sont nécessaires ; les DDL MariaDB ont des commits implicites. `spring.jpa.hibernate.ddl-auto=validate` empêche un démarrage MS3 de modifier silencieusement le schéma. Les scripts [avant/après](db/migration/verify-external-uuid.sql) et [UUID après](db/migration/verify-external-uuid-after.sql) donnent les contrôles de lecture.

Les anciens messages RabbitMQ contiennent des identifiants numériques et **ne sont pas compatibles** avec les UUID chaînes. Avant d'activer les producteurs métiers des deux services, vérifier les queues sans les purger, coordonner la coupure et traiter explicitement tout ancien message. Les messages incompatibles ne doivent pas être réinterprétés ni remis en queue à l'infini. Le profil `rabbitmq-demo` publie uniquement vers la route synthétique isolée.

Essai local : compiler et tester MS3 avec `mvn test` ; migrer une base isolée contenant des lignes héritées ; vérifier les comptes, IDs numériques, montants, statuts, relations et UUIDs. Avec RabbitMQ et MS4 disponibles, activer la messagerie opt-in de chacun sur **des bases de test**, confirmer une commande jetable authentifiée par MS1, observer un unique JSON UUID, puis les états `PENDING`, `ASSIGNED` et suivants. Ne pas utiliser les commandes clients existantes pour cette démonstration. Le test de bout en bout ne peut être déclaré réussi qu'après observation des deux services réels.

# MS5 — Gestion coopérative et communication avec MS2

## Présentation

MS5 gère les besoins des clients, les annonces de collecte et les propositions de récolte. Il possède ses propres données métier. Pour vérifier les produits et les récoltes, et pour réserver une quantité, il communique avec MS2 (gestion agricole).

Deux échanges complémentaires relient MS5 et MS2 :

- **OpenFeign**, pour les vérifications et la réservation qui doivent être confirmées immédiatement;
- **RabbitMQ**, pour transmettre à MS2 la quantité réellement reçue, sans attendre que MS2 traite la mise à jour.

Les services concernés sont :

| Composant | Nom d’application | Port local | Rôle |
|---|---|---:|---|
| Eureka | `Eureka` | 8761 | Registre des microservices |
| MS2 | `agricultural-management-service` | 8082 | Produits et récoltes |
| MS5 | `cooperative-management-service` | 8085 | Besoins, annonces et propositions |
| API Gateway | `api-gateway` | 9000 | Point d’accès HTTP aux API |
| RabbitMQ Management | — | 15672 | Interface de suivi du broker |

## Rôle d’Eureka et de l’API Gateway

MS2 et MS5 s’enregistrent auprès d’Eureka. Ils y publient leur nom de service et leur disponibilité. Eureka permet à MS5 de retrouver MS2 par son nom d’application, sans inscrire son adresse réseau dans le client Feign.

Le client OpenFeign de MS5 utilise le nom `agricultural-management-service`. Il s’agit d’un appel **interne entre microservices** : il passe par la découverte Eureka, et non par l’API Gateway.

L’API Gateway est le point d’entrée utilisé par les clients HTTP, notamment Postman :

- `/api/ms5/**` est acheminé vers MS5, sur le port local 8085;
- `/api/ms2/**` est acheminé vers MS2, sur le port local 8082.

Dans la configuration actuelle, ces routes de Gateway sont déclarées explicitement dans `ApiGatewayApplication` avec les adresses locales. Eureka est bien activé pour l’application Gateway, mais ces deux routes ne sont pas des routes dynamiques `lb://` résolues par Eureka. Ainsi, **Feign utilise Eureka pour MS5 → MS2, tandis que le Gateway achemine les requêtes HTTP selon ses routes configurées**.

Dans `application.properties`, MS5 déclare son nom d’application, son port, l’adresse d’Eureka, les délais OpenFeign et la connexion RabbitMQ. MS2 déclare également son nom, son port, Eureka et RabbitMQ. La configuration du Gateway contient son port et son enregistrement auprès d’Eureka; ses destinations MS2/MS5 sont définies dans `ApiGatewayApplication`.

## Communication synchrone — MS5 → MS2 avec OpenFeign

Un appel synchrone signifie que MS5 attend la réponse de MS2 avant de poursuivre l’opération métier. Cette communication est utilisée lorsqu’une réponse de MS2 est nécessaire pour décider si l’action demandée est valide.

Le client Feign de MS5 expose les appels suivants :

| Situation métier dans MS5 | Appel à MS2 | Vérification ou action |
|---|---|---|
| Création d’un besoin | `GET /api/ms2/products/{id}` | Confirmer que le produit existe |
| Création d’une proposition | `GET /api/ms2/recoltes/{id}` | Vérifier l’existence et la disponibilité de la récolte, sa quantité disponible et sa correspondance avec le produit demandé |
| Acceptation d’une proposition | `POST /api/ms2/recoltes/{id}/reserver` | Demander la réservation de la quantité acceptée |

Lorsqu’une proposition est acceptée, le déroulement est le suivant :

1. MS5 demande à MS2 de réserver la quantité acceptée.
2. MS2 vérifie la disponibilité, enregistre la réservation et répond à MS5.
3. MS5 marque la proposition comme acceptée uniquement si MS2 confirme la réservation.

La réponse de MS2 confirme la réservation de la quantité; la décision métier d’accepter la proposition reste prise et enregistrée par MS5. Si MS2 ne confirme pas, MS5 ne doit pas enregistrer l’acceptation.

Les appels Feign ont un délai maximal de connexion configuré à **3 secondes** et un délai de lecture de **5 secondes**. En cas d’indisponibilité ou de délai dépassé, l’opération dépendante de MS2 échoue; les indisponibilités Feign concernées sont renvoyées comme une erreur **503 Service Unavailable**. Aucun résultat de vérification fictif ne remplace la réponse de MS2.

## Communication asynchrone — MS5 → RabbitMQ → MS2

La communication asynchrone concerne une autre étape du cycle métier : **la réception réelle de la récolte au dépôt**. Elle ne sert pas à accepter la proposition ni à réserver la quantité.

Quand MS5 enregistre une réception, il publie un événement nommé `QuantiteRecolteRecue` dans la file durable :

`quantiteRecolteRecueQueue`

Le message JSON contient les informations nécessaires à MS2 :

```json
{
  "evenementId": "UUID unique de l'événement",
  "recolteId": "UUID de la récolte",
  "quantiteRecue": 10
}
```

MS2 possède un consumer RabbitMQ qui écoute cette file. À la réception du message, il identifie la récolte et ajoute la quantité reçue à son champ `quantiteRecue`.

Le déroulement est donc :

1. MS5 enregistre la quantité réellement reçue sur la proposition.
2. Le producteur de MS5 publie l’événement dans RabbitMQ.
3. Le consumer de MS2 reçoit l’événement et met à jour la récolte.

MS5 n’attend pas une réponse métier de MS2 pour cette mise à jour. Lorsque MS2 consomme le message immédiatement, la file peut rester vide; lorsqu’il est arrêté, le message peut apparaître comme message prêt (`Ready`) dans RabbitMQ jusqu’à la reprise du consumer.

## Différence entre réservation et réception

La **réservation** est synchrone : elle réduit la quantité disponible dans MS2 avant que MS5 confirme l’acceptation. MS5 doit obtenir la confirmation de MS2.

La **réception réelle** est asynchrone : elle est déclarée dans MS5 après la livraison, puis transmise à MS2 par RabbitMQ pour actualiser `quantiteRecue`.

Ces opérations correspondent à des moments différents du processus et ne doivent pas être confondues.

## Configuration et limites actuelles de RabbitMQ

MS5 et MS2 déclarent la même file durable `quantiteRecolteRecueQueue`. Le producteur de MS5 convertit l’événement en JSON et l’envoie directement à cette file. Le consumer de MS2 désérialise le message puis appelle le service de gestion des récoltes.

Chaque événement contient désormais un `evenementId` UUID unique enregistré dans une table de déduplication côté MS2 avant la mise à jour définitive de la récolte. Un même événement rejoué est ignoré.

Cette version ne comprend toujours pas de table Outbox, de mécanisme de Retry applicatif ni de Dead Letter Queue dédiée. En conséquence :

- il n’y a pas encore de garantie de republication par MS5 si RabbitMQ est indisponible;
- la file durable ne remplace pas un mécanisme Outbox ou une stratégie de retry transactionnel.

## Composants principaux

| Composant | Responsabilité |
|---|---|
| `openfeign/AgriculturalManagementClient.java` (MS5) | Décrit les appels REST synchrones de MS5 vers MS2 |
| `producer/CooperativeEventProducer.java` (MS5) | Crée le message JSON et le publie dans la file RabbitMQ |
| `dto/event/QuantiteRecolteRecueEvent.java` (MS5 et MS2) | Définit les données échangées : identifiant unique de l'événement, UUID de récolte et quantité reçue |
| `consumer/QuantiteRecolteRecueConsumer.java` (MS2) | Lit le message RabbitMQ et demande la mise à jour de la récolte |
| `ApiGatewayApplication.java` (Gateway) | Déclare les routes HTTP vers MS2 et MS5 |

Dans cette version locale, l’endpoint de réservation MS2 n’utilise pas de clé interne partagée. Cette configuration simplifiée est destinée aux tests locaux et ne doit pas être exposée à un réseau non fiable.

## Accès aux API concernées

Les requêtes destinées à MS5 sont disponibles sous `/api/ms5/` via le Gateway (`localhost:9000`). Les principaux endpoints du flux sont :

| Action | Méthode et chemin |
|---|---|
| Créer un besoin | `POST /api/ms5/besoins` |
| Créer une annonce | `POST /api/ms5/annonces-collecte` |
| Créer une proposition | `POST /api/ms5/annonces-collecte/{id}/propositions` |
| Décider et, en cas d’acceptation, demander la réservation MS2 | `PATCH /api/ms5/propositions/{id}/decision` |
| Enregistrer une réception et publier l’événement RabbitMQ | `PATCH /api/ms5/propositions/{id}/reception` |
| Consulter une récolte dans MS2 | `GET /api/ms2/recoltes/{UUID}` |

Les identifiants `productId` et `recolteId` transmis de MS5 à MS2 sont des UUID provenant de MS2. L’endpoint de consultation d’une récolte permet notamment de voir la quantité disponible et `quantiteRecue` après traitement de l’événement.

## Périmètre actuel concernant MS1

La communication synchrone MS5 → MS1 n’est **pas encore implémentée**. MS5 ne vérifie donc pas auprès de MS1 l’existence, le statut ou le rôle d’un client, d’un responsable ou d’un agriculteur. Les identifiants correspondants enregistrés par MS5 ne constituent pas une preuve d’existence d’un compte.

L’API Gateway possède déjà une route `/api/ms1/**` vers le service utilisateur local, mais cette route ne signifie pas que MS5 appelle MS1. Une évolution ultérieure pourra ajouter un client OpenFeign pour MS1 et effectuer les vérifications de compte nécessaires avant les opérations métier concernées.

## Résumé

MS5 orchestre les opérations coopératives. Il consulte MS2 par OpenFeign lorsque la validation ou la réservation doit être confirmée immédiatement. Après la réception effective d’une quantité, il publie un événement dans RabbitMQ; MS2 le consomme ensuite pour mettre à jour les données de récolte. Eureka sert à la découverte de MS2 par Feign, tandis que l’API Gateway expose les routes HTTP de MS5 et MS2 aux clients.

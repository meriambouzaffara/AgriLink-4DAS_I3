# MS5 — Gestion coopérative et communication avec MS2

## Présentation

MS5 gère les besoins des clients, les annonces de collecte et les propositions de récolte. Il possède ses propres données métier. Pour vérifier les produits et les récoltes, et pour réserver une quantité, il communique avec MS2 (gestion agricole).

## Exécution avec Docker Compose

Le service MS5 et sa base MySQL dédiée sont déclarés dans `Backend/docker-compose.yml`. Avant le démarrage, ajoute ces variables à `Backend/.env` (ne committe pas ce fichier) :

```dotenv
MYSQL_ROOT_PASSWORD=<mot-de-passe-root-mysql>
MS5_DB_USERNAME=agrilink_ms5
MS5_DB_PASSWORD=<mot-de-passe-ms5>
```

Depuis le dossier `Backend`, lance :

```powershell
.\cooperative-management-service\mvnw.cmd -f .\cooperative-management-service\pom.xml -DskipTests package
docker compose up -d --build cooperative-management-service
```

La première commande construit le JAR utilisé par le Dockerfile, sur le même principe que MS1 et MS6. Compose démarre également les dépendances déclarées (MySQL, Eureka, MS1, RabbitMQ et Keycloak). MS5 est accessible sur `http://localhost:8085`; sa base de données est conservée dans le volume `ms5-database`.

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
| Acceptation d’une proposition | `POST /api/ms2/recoltes/{id}/reserver` (appel interne Feign) | Demander à MS2 de réserver la quantité acceptée |

Cet endpoint de réservation est nécessaire au fonctionnement de la communication synchrone, mais il est appelé automatiquement par MS5. Pour tester le parcours normal dans Postman, envoie `PATCH /api/ms5/propositions/{id}/decision` avec le statut `ACCEPTEE` et la quantité acceptée; MS5 appellera ensuite MS2. Le `POST` direct vers MS2 sert uniquement à tester cet endpoint séparément.

Lorsqu’une proposition est acceptée, le déroulement est le suivant :

1. MS5 demande à MS2 de réserver la quantité acceptée.
2. MS2 vérifie la disponibilité, enregistre la réservation et répond à MS5.
3. MS5 marque la proposition comme acceptée uniquement si MS2 confirme la réservation.

La réponse de MS2 confirme la réservation de la quantité; la décision métier d’accepter la proposition reste prise et enregistrée par MS5. Si MS2 ne confirme pas, MS5 ne doit pas enregistrer l’acceptation.

Concrètement, MS5 attend au maximum **3 secondes pour se connecter à MS2**, puis **5 secondes pour recevoir sa réponse**. Si MS2 est arrêté ou répond trop tard, MS5 arrête l’opération et renvoie une erreur **503 — service temporairement indisponible**. MS5 ne fait pas semblant que la vérification ou la réservation a réussi.

## Communication asynchrone — MS5 → RabbitMQ → MS2

La communication asynchrone concerne une autre étape du cycle métier : **la réception réelle de la récolte au dépôt**. Elle ne sert pas à accepter la proposition ni à réserver la quantité.

Quand MS5 enregistre une réception, il sauvegarde l’événement `QuantiteRecolteRecue` dans la table Outbox dans la même transaction métier. Le publisher MS5 l’envoie ensuite avec confirmation du broker dans la file durable :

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

1. MS5 enregistre la quantité réellement reçue sur la proposition et l’événement Outbox de façon atomique.
2. Le publisher MS5 envoie l’événement persistant dans RabbitMQ et ne le marque publié qu’après confirmation.
3. Le consumer de MS2 reçoit l’événement et met à jour la récolte de façon idempotente.
4. En cas d’échec de traitement, MS2 retente trois fois puis route le message vers `quantiteRecolteRecue.dlq`.

MS5 n’attend pas une réponse métier de MS2 pour cette mise à jour. Dans RabbitMQ Management, ouvre la file `quantiteRecolteRecueQueue` et regarde `Ready` :

- `Ready = 1` : un message attend d’être traité, par exemple si MS2 est arrêté au moment de la réception.
- `Ready = 0` : aucun message n’attend dans la file. Si MS2 fonctionne, il a probablement déjà consommé le message; vérifie `quantiteRecue` dans MS2 pour confirmer la mise à jour.
Pour voir le passage de `1` à `0`, arrête MS2, enregistre une réception dans MS5, puis constate `Ready = 1`. Redémarre MS2 : il consomme le message, `Ready` revient à `0` et `quantiteRecue` est mise à jour.

## Différence entre réservation et réception

La **réservation** est synchrone : elle réduit la quantité disponible dans MS2 avant que MS5 confirme l’acceptation. MS5 doit obtenir la confirmation de MS2.

La **réception réelle** est asynchrone : elle est déclarée dans MS5 après la livraison, puis transmise à MS2 par RabbitMQ pour actualiser `quantiteRecue`.

Ces opérations correspondent à des moments différents du processus et ne doivent pas être confondues.

## Composants principaux

| Composant | Responsabilité |
|---|---|
| `openfeign/AgriculturalManagementClient.java` (MS5) | Décrit les appels REST synchrones de MS5 vers MS2 |
| `producer/CooperativeEventProducer.java` (MS5) | Crée et stocke l’événement Outbox dans la transaction métier |
| `producer/OutboxPublisher.java` (MS5) | Publie les événements en attente avec confirmation et retry progressif |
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

La communication synchrone MS5 → MS1 est implémentée avec OpenFeign. MS5 appelle :

`GET http://user-management-service/api/ms1/users/me`

La configuration Feign transmet le JWT Bearer de la requête utilisateur vers MS1. MS1 identifie alors l’utilisateur par son `keycloakId`, vérifie son profil et retourne son identifiant numérique, son rôle et son statut. MS5 utilise les valeurs vérifiées plutôt que les identifiants envoyés par le client :

- besoin : rôle `CLIENT`, `clientId` dérivé du profil MS1 ;
- annonce et décision/réception d’une proposition : rôle `RESPONSABLE_COOPERATIVE`, responsable dérivé du profil et propriétaire de l’annonce vérifié ;
- proposition : rôle `AGRICULTEUR`, agriculteur dérivé du profil et propriétaire Keycloak de la récolte comparé à MS2.

Les besoins sont filtrés par le client connecté; les annonces et propositions sont filtrées selon le rôle et le responsable/agriculteur connecté. Un identifiant de profil fourni dans le JSON n’est pas considéré comme une preuve d’identité.

Les appels Feign ont des délais de connexion/lecture, un retry limité et un circuit breaker. Une indisponibilité MS1/MS2 renvoie `503`; les réponses d’authentification MS1 restent `401`/`403`.

À la réception, MS5 enregistre l’événement JSON dans une table Outbox dans la même transaction que les données métier. Un publisher le transmet ensuite à RabbitMQ avec confirmation du broker et reprend les échecs avec délai progressif. MS2 retente trois fois le traitement d’un message en échec, puis le place dans `quantiteRecolteRecue.dlq`. Le consumer MS2 déduplique avec `evenementId`.

MS5 est configuré comme resource server OAuth2 pour Keycloak :

- `KEYCLOAK_ISSUER_URI` : URL du realm Keycloak ;
- `KEYCLOAK_JWK_SET_URI` : URL des clés publiques du realm ;
- Valeurs locales par défaut : `http://localhost:8081/realms/agrilink`.
- En exécution dans Docker, l'issuer du token reste `http://localhost:8081/realms/agrilink`, mais l'URL JWK peut être surchargée vers `http://keycloak:8080/realms/agrilink/protocol/openid-connect/certs` via `KEYCLOAK_JWK_SET_URI`.

Tous les endpoints MS5 nécessitent désormais un JWT Bearer, sauf l’Actuator et Swagger. Le JWT doit avoir été obtenu auprès du realm `agrilink`.

## Résumé

MS5 orchestre les opérations coopératives. Il consulte MS2 par OpenFeign lorsque la validation ou la réservation doit être confirmée immédiatement. Après la réception effective d’une quantité, il publie un événement dans RabbitMQ; MS2 le consomme ensuite pour mettre à jour les données de récolte. Eureka sert à la découverte de MS2 par Feign, tandis que l’API Gateway expose les routes HTTP de MS5 et MS2 aux clients.

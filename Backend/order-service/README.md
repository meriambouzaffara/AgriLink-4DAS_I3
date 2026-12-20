# MS3 — Gestion des commandes

**Suivi individuel de Khaled · AgriLink · Intégration vérifiée le 20 décembre 2026**

MS3 crée les commandes, calcule les montants en dinars tunisiens, conserve les prix de chaque ligne et contrôle l’accès à l’historique du client. À la confirmation, il réserve le stock de démonstration et demande une livraison à MS4. Il applique ensuite les changements de statut reçus et autorise l’annulation tant que la préparation n’a pas commencé.

## Architecture intégrée

MS3 utilise Java 17, Spring Boot 4.0.10, Spring Cloud 2025.1.5, Spring Data JPA, OpenFeign, Spring AMQP et MySQL 8.4. Les profils actifs sont `integration,integration-demo,rabbitmq`. L’identité provient de MS1 et le catalogue de démonstration reste en mémoire.

```mermaid
flowchart LR
    UI["Angular · 4200"] -->|Connexion via le proxy Angular| KC["Keycloak · 8081"]
    UI -->|JWT · commandes et profil| GW["API Gateway · 9000"]
    GW -->|lb://order-service| MS3["MS3 · 8087"]
    GW -->|Profil| MS1["MS1 · 8083"]
    MS3 -->|OpenFeign · JWT du client| MS1
    MS7["MS7 · 3007"] -->|GET commande avec JWT| MS3
    MS3 --> DB[("MySQL · agrilink_orders")]
    MS3 -->|order.confirmed| MQ["RabbitMQ"]
    MQ -->|Commande confirmée| MS4["MS4 · 8084"]
    MS4 -->|delivery.status.changed| MQ
    MQ -->|État de livraison| MS3
```

Eureka publie les adresses des services. La Gateway vérifie le JWT et résout `lb://order-service`. MS3 transmet le Bearer à `user-management-service` par OpenFeign pour appeler `GET /api/ms1/users/me`. Il exige un profil `CLIENT` actif et contrôle la propriété de la commande avec l’identifiant numérique MS1. L’en-tête `X-Customer-Id` ne permet pas de s’authentifier en intégration.

### Identifiants à utiliser

| Champ | Type | Usage |
|---|---|---|
| `id` de commande | `Long` MS3 | Chemin REST et page Angular `/commandes/5`. MS7 transmet cet identifiant sous forme de chaîne décimale dans `commandeId`, par exemple `"5"`. |
| `externalOrderId` | UUID créé par MS3 | Référence stable de la commande, appelée `orderId` dans les événements et dans MS4. |
| `clientId` de la commande | `Long` MS1 | Colonne `commande.client_id` et historique `/api/orders/customer/{id}`. |
| `keycloakId` du profil MS1 | UUID Keycloak | Sujet du JWT, `externalCustomerId` dans MS3, `customerId` dans le message de confirmation et `clientId` dans la réclamation MS7. |
| `deliveryId` | UUID créé par MS4 | Identifie la livraison. MS3 le rattache à la commande dans `commande.delivery_id` lors du retour de MS4. |

## Démarrer les 11 conteneurs vérifiés

Les commandes suivantes utilisent **PowerShell** depuis la racine du dépôt, sur la branche `integration-ms3-step29a`. Prévoir Docker Desktop en mode Linux, Compose compatible avec `!override` (version vérifiée 5.8.1), JDK 17, Maven 3.9 et Node.js avec npm pour Angular 21 (Node.js 26.13.1 lors de la vérification). Docker construit MS4 avec Java 21 et MS7 avec Node.js 22.

| Services Compose | Accès depuis Windows |
|---|---|
| `eureka`, `api-gateway` | [Eureka](http://localhost:8761/), [Gateway](http://localhost:9000) |
| `keycloak`, `rabbitmq` | [Keycloak](http://localhost:8081/), AMQP `5673`, [console RabbitMQ](http://localhost:15673/) |
| `user-management-service`, `order-service` | MS1 `8083` avec H2 sur volume, MS3 `8087` |
| `delivery-service`, `customer-relations-service` | MS4 `8084`, MS7 `3007` |
| `ms3-database`, `ms4-database`, `ms7-database` | Deux MySQL distincts et un MongoDB, sans port publié sur l’hôte |

### 1. Préparer les variables locales

```powershell
Set-Location Backend
docker version
docker compose version
$dc = @('compose', '-p', 'agrilink29b', '-f', 'docker-compose.yml', '-f', 'compose.step29b.yml')
```

**Volume existant** — conserver le fichier local `Backend/.env` et les valeurs utilisées à l’initialisation. Si ce fichier manque, récupérer les valeurs correspondantes avant de relancer les services. Changer les variables ne met pas à jour les comptes d’une base déjà initialisée.

**Première installation, volumes vierges uniquement** — ce bloc génère les valeurs locales sans les afficher et reprend le mot de passe du broker défini par Compose. Le fichier `.env` est ignoré par Git.

```powershell
if (Test-Path .env) { throw 'Conserver le fichier .env existant.' }
$config = docker @dc config --no-interpolate --format json | ConvertFrom-Json
$broker = $config.services.rabbitmq.environment.RABBITMQ_DEFAULT_PASS
if (-not $broker) { throw 'Configuration RabbitMQ introuvable.' }
$keys = 'MS3_DB_ROOT_PASSWORD','MS3_DB_PASSWORD','MS4_DB_ROOT_PASSWORD','MS4_DB_PASSWORD',
        'KC_BOOTSTRAP_ADMIN_PASSWORD','KEYCLOAK_ADMIN_CLIENT_SECRET'
$lines = foreach ($key in $keys) {
    $value = node -p "require('node:crypto').randomBytes(24).toString('hex')"
    if ($LASTEXITCODE -ne 0) { throw 'Échec de la génération locale.' }
    "$key=$value"
}
$lines += "MS3_RABBITMQ_PASSWORD=$broker"
$lines | Set-Content -Encoding ascii -Path .env
```

### 2. Construire et démarrer le périmètre MS3

Les Dockerfiles d’Eureka, de la Gateway et de MS1 copient les JAR depuis `target/`. Les trois autres applications se compilent dans leurs images. Garder la même session PowerShell dans `Backend/`.

```powershell
docker @dc config --quiet
if ($LASTEXITCODE -ne 0) { throw 'Configuration Compose invalide.' }
foreach ($module in 'Eureka','api-gateway','user-management-service') {
    mvn -B -f "$module/pom.xml" '-Dmaven.test.skip=true' package
    if ($LASTEXITCODE -ne 0) { throw "Échec de compilation de $module" }
}
$apps = 'eureka','user-management-service','order-service','delivery-service','customer-relations-service'
docker @dc build @apps api-gateway
if ($LASTEXITCODE -ne 0) { throw 'Échec de construction des images.' }
docker @dc up -d --wait --wait-timeout 300 keycloak rabbitmq ms3-database ms4-database ms7-database @apps
if ($LASTEXITCODE -ne 0) { throw 'Vérifier les journaux des services.' }
docker @dc up -d --no-deps api-gateway
docker @dc ps
```

La commande développée pour consulter l’état est `docker compose -p agrilink29b -f docker-compose.yml -f compose.step29b.yml ps`. Le lancement séparé de la Gateway avec `--no-deps` évite de démarrer MS5 et sa base. Un lancement global inclurait aussi MS2 et MS6. La surcharge active `DELIVERY_RABBITMQ_BUSINESS_ENABLED=true` sur MS4 et conserve les ports Windows `5672` et `15672` libres pour le broker local. Les conteneurs utilisent `rabbitmq:5672`.

MySQL initialise `agrilink_orders` à partir de [001-schema.sql](db/init/001-schema.sql) uniquement sur un volume vide. Hibernate valide le schéma. Les tables `commande` et `ligne_commande` conservent le total en `DECIMAL(15,3)`, les quantités et les prix figés. La [migration UUID](db/migration/2026-12-10-external-uuid.sql) concerne les anciennes bases MariaDB, hors de cette initialisation Docker.

### 3. Configurer Keycloak sur un volume neuf

Dans la [console d’administration](http://localhost:8081/admin/), utiliser le compte initial défini par `KC_BOOTSTRAP_ADMIN_USERNAME` et `KC_BOOTSTRAP_ADMIN_PASSWORD` (nom par défaut `admin`). Le montage d’import ne fournit pas de royaume prêt à l’emploi sur cette branche.

1. Créer le royaume `agrilink` et les rôles de royaume `CLIENT`, `TRANSPORTEUR`, `AGRICULTEUR` et `ADMIN`.
2. Créer le client OpenID Connect public `agrilink-frontend`. Désactiver **Client authentication**, activer **Direct access grants**, définir **Valid redirect URIs** à `http://localhost:4200/*` et **Web origins** à `http://localhost:4200`.
3. Créer le client OpenID Connect confidentiel `agrilink-user-service`. Activer **Client authentication** et **Service accounts roles**. Dans **Credentials**, reporter le secret généré par Keycloak dans `KEYCLOAK_ADMIN_CLIENT_SECRET` du fichier local `.env`, à la place de la valeur initiale.
4. Dans **Service account roles**, attribuer les rôles du client `realm-management` suivants — `manage-users`, `view-users`, `query-users` et `view-realm`.
5. Dans **Client scopes** de `agrilink-user-service`, ajouter **`kc-admin-api` comme portée par défaut**. Avec Keycloak 26.8.3, son absence a produit un jeton sans l’audience de l’API d’administration. L’obtention du jeton réussissait, mais l’API Admin répondait `401` et l’inscription MS1 renvoyait `502`.
6. Recréer uniquement MS1 pour charger le secret correspondant, puis attendre son enregistrement dans Eureka.

```powershell
docker @dc up -d --no-deps --force-recreate user-management-service
$registry = Invoke-RestMethod -Uri 'http://localhost:8761/eureka/apps' -Headers @{Accept='application/json'}
$registry.applications.application | ForEach-Object { "$($_.name) $($_.instance.status)" }
docker @dc exec -T rabbitmq rabbitmqctl list_queues name consumers messages
```

Après le délai de découverte, vérifier les cinq inscriptions `UP` (Gateway, MS1, MS3, MS4, MS7) et un consommateur sur chacune des deux files métier. Sur une installation déjà configurée, conserver le royaume et passer directement aux contrôles.

### 4. Lancer Angular et passer une commande

Depuis `Backend/`, dans un terminal dédié au serveur de développement :

```powershell
Set-Location ../Frontend/agrilink-frontend
npm ci
npm start
```

Ouvrir [la connexion](http://localhost:4200/login). Sur une base neuve, créer un compte `CLIENT` par le lien d’inscription de MS1, puis se connecter. Angular transmet la demande de jeton à Keycloak via le proxy `/realms/agrilink/protocol/openid-connect/token` et résout le profil via `/api/ms1/users/me` sur la Gateway. Les commandes partent directement vers `http://localhost:9000/api/orders`.

Dans [le panier](http://localhost:4200/panier), ajouter 2 kg de tomates et 1 kg de pommes de terre. Vérifier le total de **13,000 TND**. L’adresse MS1 est préremplie si elle existe et reste modifiable. Saisir une adresse de 1 à 255 caractères après suppression des espaces en début et fin de chaîne. Cliquer sur **Commander**, ouvrir [Mes commandes](http://localhost:4200/commandes), puis la fiche de la commande créée et cliquer sur **Confirmer la commande**. Pour tester l’annulation séparément, créer une deuxième commande et l’annuler avant préparation.

## API REST et documentation interactive

Les cinq opérations requièrent le JWT du client dans l’en-tête `Authorization` avec le schéma Bearer. Base publique locale : `http://localhost:9000`.

| Méthode et chemin | Résultat attendu |
|---|---|
| `POST /api/orders` | `201` — commande `PENDING`, prix calculés par MS3 |
| `GET /api/orders/{id}` | `200` — détail de la commande du client, `404` si absente ou étrangère |
| `GET /api/orders/customer/{id}` | `200` — historique pour l’identifiant numérique MS1 du client connecté |
| `PATCH /api/orders/{id}/confirm` | `200` — commande `CONFIRMED` et publication après validation de la transaction |
| `PATCH /api/orders/{id}/cancel` | `200` — commande éligible passée à `CANCELLED` |

Exemple de corps pour la création :

```json
{
  "lignes": [
    { "produitId": 101, "quantite": 2 },
    { "produitId": 102, "quantite": 1 }
  ],
  "deliveryAddress": "Midoun, Djerba, Tunisia"
}
```

Accès direct à MS3 intégré : [Swagger UI](http://localhost:8087/swagger-ui/index.html) et [OpenAPI JSON](http://localhost:8087/v3/api-docs). Dans Swagger, utiliser **Authorize** avec le JWT du client actif. En mode autonome `dev-mock` uniquement, les [pages Swagger](http://localhost:8083/swagger-ui/index.html) et [OpenAPI](http://localhost:8083/v3/api-docs) utilisent le port 8083, réservé à MS1 dans la pile intégrée.

### Échanges avec MS4 et contrôle de propriété par MS7

| Sens | Exchange | Clé de routage | File consommée |
|---|---|---|---|
| MS3 → MS4 | `agrilink.ms3.orders.exchange` | `order.confirmed` | `agrilink.ms4.order-confirmed.queue` |
| MS4 → MS3 | `agrilink.ms4.delivery.exchange` | `delivery.status.changed` | `agrilink.ms3.delivery-status.queue` |

MS4 crée une livraison `PENDING` et renvoie son UUID. Consulter `GET http://localhost:8084/api/ms4/deliveries/order/{externalOrderId}`. L’affectation du transporteur (`ASSIGNED`) fait évoluer la commande vers `IN_PREPARATION`. Les étapes `PICKED_UP` et `IN_TRANSIT` correspondent à `SHIPPED`, puis `DELIVERED` termine le suivi. Voir le [contrat MS3–MS4](MS3-MS4-CONTRACT.md).

Pour `POST http://localhost:3007/api/ms7/complaints`, MS7 reçoit le Bearer du client, les en-têtes concordants `x-utilisateur-id` et `x-utilisateur-role`, ainsi que `clientId`, `commandeId`, `sujet` et `description`. Avant toute écriture MongoDB, MS7 vérifie le profil MS1 puis appelle `GET /api/orders/{id}` sur MS3 avec le Bearer d’origine. Le [contrat MS3–MS7](MS3-MS7-CONTRACT.md) décrit les identifiants et les erreurs.

## Résultats vérifiés le 20 décembre 2026

Les identifiants ci-dessous appartiennent aux données isolées de la session. Une nouvelle exécution produit ses propres identifiants.

### Tests ciblés et simulations

Les [tests Java de MS3](src/test/java/com/agrilink/order) couvrent notamment les règles métier, la validation, les contrôleurs MVC, la résolution Feign simulée et le traitement des événements. Ces tests isolés ne démontrent pas la connectivité réseau. Côté Angular, `npm run build` a réussi et `npm run test:ms3` a validé **27 tests sur 27**, dont les limites de longueur et la sérialisation de l’adresse.

### Services réels sous Docker — étapes 29B et 29C-A

| Vérification | Observation |
|---|---|
| Démarrage | Après résolution des blocages initiaux de téléchargement et de configuration du royaume, 11 conteneurs en fonctionnement, bases et broker sains, cinq services `UP` dans Eureka. |
| Keycloak et MS1 | Inscription `201` de deux clients et d’un transporteur. Jeton et profil `/me` obtenus avec `200`. Les clients MS1 1 et 2 étaient `ACTIVE` et leurs UUID correspondaient aux sujets des JWT. |
| Gateway et OpenFeign | Création sans JWT refusée avec `401`. Avec JWT, `201` puis détail et historique `200`. MySQL a confirmé la commande 1 du client 1 à `13.000` TND. |
| Livraison et annulation | Commande 1 : `PENDING → CONFIRMED → IN_PREPARATION → SHIPPED → DELIVERED`. UUID de livraison lié dans MySQL. Un message de confirmation et cinq événements de livraison acquittés. Commande 2 annulée avec `200`, état `CANCELLED` en base. |
| Réclamations MS7 | Commande 1 détenue par le client 1 : `201`, document MongoDB `6b2857107b633d74c7231646`. Commande inexistante ou appartenant à un autre client : `404`. MS3 arrêté brièvement : `503`. Aucune écriture pour ces refus. Après redémarrage, MS3 est revenu à `UP`. |

### Chrome piloté par Playwright — étapes 29C-B et 29C-C

- **29C-B** — prévols CORS `200` pour l’origine `http://localhost:4200`, avec `Authorization` et `Content-Type` autorisés. Connexion réelle, historique et détail validés. Le panier sans adresse recevait `400`. Après création des commandes 3 et 4 par API, le client a confirmé la commande 3 et annulé la commande 4 depuis Chrome (deux réponses `200`).
- **29C-C** — avec les seuls 11 conteneurs, connexion Keycloak et résolution du client MS1 1 réussies. Les cinq produits sont apparus sans appel à `/api/dev/products`. Une adresse vide ou de 256 caractères a bloqué l’envoi. Le client 1 n’avait pas d’adresse enregistrée, donc l’adresse a été saisie manuellement.
- **Commande 5 créée dans Chrome** — `POST` via la Gateway `201`, montant `13.000` TND, historique et détail `200` avec « En attente ». Confirmation `200` et affichage « Confirmée ». MS4 a renvoyé `200` avec une livraison `PENDING` à la même adresse. MySQL a confirmé le rattachement.

| Référence de la commande 5 | UUID |
|---|---|
| `externalOrderId` | `30a61efb-106f-47be-9cc1-439ca1baceff` |
| `deliveryId` | `4edf8c99-8699-4745-bd40-98e103f8fa87` |

## Limites et conditions de reproduction

- **MS2** — les produits agricoles ont des UUID alors que MS3 attend des `Long`. Aucune réservation réelle de stock MS2. Le panier Angular en développement propose les produits de démonstration 101 à 105 (tomates, pommes de terre, carottes, oignons, pommes). Les quantités affichées par défaut sont indicatives. MS3 contrôle les quantités et les prix. Les appels de la marketplace MS2 peuvent échouer dans ce périmètre.
- **RabbitMQ** — publication au mieux après commit, sans outbox transactionnelle ni garantie de traitement exactement une fois. Une commande confirmée en base ne prouve pas à elle seule la création de la livraison.
- **Keycloak** — tout nouveau volume nécessite la configuration du royaume et de la portée par défaut `kc-admin-api`. Le préremplissage avec une adresse MS1 non vide reste à vérifier dans Chrome.
- **Gateway** — la route MS3 utilise `lb://order-service`. Les routes MS4 et MS7 ciblent encore `localhost` depuis le conteneur Gateway. Les contrôles de livraison et de réclamation ont utilisé directement les ports hôte 8084 et 3007.

## Suivi individuel — principaux jalons

| Date | Réalisation | Commits |
|---|---|---|
| 26/11/2026 | Initialisation, entités, DTO, exceptions, API REST et tests | `b08960e`, `4abe9b2`, `5fb4251`, `7588056`, `7dd25fb` |
| 09/12/2026 | CORS, Eureka, Gateway, OpenFeign et contrat RabbitMQ | `3bbec31`, `8fc9838`, `e14b979`, `0542cb8`, `bd1115b` |
| 20/12/2026 | Assemblage, conteneurs, intégration MS4 et validation Angular | `1362471`, `f19268d`, `5f9e266`, `6d403b5`, `ee2d804` |

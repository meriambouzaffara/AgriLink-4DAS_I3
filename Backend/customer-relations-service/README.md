# MS7 — Gestion de la relation client

MS7 permet aux clients de déposer une réclamation liée à une commande, de suivre les échanges et de noter un agriculteur. Le service NestJS écoute sur le port `3007` et conserve les collections `complaints`, `complaintMessages` et `reviews` dans MongoDB 7, base `agrilink_customer_db`.

## Architecture et authentification

Angular utilise `http://localhost:9000/api/ms7`. La Gateway vérifie le JWT Keycloak et achemine `/api/ms7/**` vers `lb://customer-relations-service` grâce à Eureka. La configuration CORS accepte l’origine `http://localhost:4200`, les méthodes de l’API et les en-têtes `Authorization` et `Content-Type`.

Pour chaque opération protégée, le garde asynchrone `UtilisateurGuard` transmet le Bearer à MS1 via `GET /api/ms1/users/me`. MS7 exige un profil `ACTIVE` et utilise son UUID Keycloak, son identifiant numérique MS1 et son rôle. `RolesGuard` applique ensuite les droits de l’opération. Une autorisation absente ou mal formée entraîne un `401`, un profil inactif ou un rôle interdit un `403`.

Envoyer uniquement le JWT dans `Authorization` avec le schéma Bearer pour identifier l’utilisateur. Les en-têtes `x-utilisateur-*` sont ignorés. MS7 déduit `clientId` ou `auteurId` du profil vérifié. Si le corps fournit cet identifiant, il doit correspondre à l’UUID Keycloak du demandeur.

## API REST

Les chemins ci-dessous sont relatifs à `/api/ms7`. Le **personnel** regroupe ici `ADMIN`, `SERVICE_CLIENT` et `AGRICULTEUR`. La mention **public** concerne l’accès direct à MS7. La Gateway exige un JWT pour toutes ces opérations, sauf les prévols CORS.

| Méthode et chemin | Accès et données | Réponse |
|---|---|---|
| `POST /complaints` | `CLIENT` propriétaire de la commande. Corps avec `commandeId`, `sujet` (3–150 caractères) et `description` (10–4 000) | `201` réclamation ouverte |
| `GET /complaints/mine` | `CLIENT` | `200` réclamations du demandeur |
| `GET /complaints` | Personnel | `200` toutes les réclamations |
| `GET /complaints/:id` | Client propriétaire ou personnel | `200` détail |
| `PATCH /complaints/:id/status` | Personnel, champ `statut`. Clôture réservée à `ADMIN` et `SERVICE_CLIENT` | `200` réclamation mise à jour |
| `POST /complaints/:complaintId/messages` | Client propriétaire ou personnel, champ `contenu` (1–2 000 caractères) | `201` message |
| `GET /complaints/:complaintId/messages` | Client propriétaire ou personnel | `200` messages du plus ancien au plus récent |
| `POST /reviews` | `CLIENT` propriétaire de la commande. Corps avec `agriculteurId`, `commandeId`, `note` entière de 1 à 5 et `commentaire` facultatif (1 000 caractères maximum) | `201` avis |
| `GET /reviews/agriculteur/:id` | Public | `200` avis de l’agriculteur |
| `GET /reviews/agriculteur/:id/average` | Public | `200` objet avec `agriculteurId`, `moyenne` et `nombreAvis` |
| `GET /reviews/:id` | Public | `200` détail de l’avis |
| `PATCH /reviews/:id` | `CLIENT` auteur, au moins un champ parmi `note` et `commentaire` | `200` avis modifié |
| `DELETE /reviews/:id` | `CLIENT` auteur | `204` sans corps |
| `GET /users/me` | Utilisateur authentifié actif | `200` profil MS1 |
| `GET /users/keycloak/:keycloakId` | Utilisateur actif, autorisation administrateur contrôlée par MS1 | `200` résumé utilisateur |
| `GET /health` | Public | `200` avec `{"status":"UP","service":"customer-relations-service"}` |

Les détails d’un avis ou d’une réclamation acceptent `?includeUsers=true` pour demander les profils associés à MS1, sous réserve des droits de consultation. Les identifiants de réclamation et d’avis sont des ObjectId MongoDB de 24 caractères hexadécimaux.

Une réclamation passe de `OPEN` à `IN_PROGRESS`, puis à `RESOLVED`. Le retour de `IN_PROGRESS` à `OPEN` et de `RESOLVED` à `IN_PROGRESS` est possible. La clôture depuis tout état non clôturé est définitive. Les messages restent consultables après clôture, mais aucun nouveau message ne peut être ajouté.

### Vérification des commandes par MS3

Pour les deux créations, `commandeId` est l’identifiant numérique MS3 sous forme de chaîne décimale positive, par exemple `"5"`. L’UUID `externalOrderId` sert aux livraisons et ne convient pas ici.

Avant toute écriture, MS7 résout `ORDER-SERVICE` dans Eureka et appelle `GET /api/orders/{commandeId}` avec le Bearer d’origine. Seul un retour `200` autorise la poursuite. Un identifiant invalide donne `400`, une commande absente ou étrangère `404`, une indisponibilité ou un délai dépassé `503`. L’index unique sur `reviews.commandeId` limite les avis à un par commande et produit un `409` en cas de doublon.

## Démarrage Docker et Gateway

Pour une installation neuve, suivre d’abord le [guide de démarrage de la pile intégrée](../order-service/README.md) pour préparer `Backend/.env`, les services requis et le royaume Keycloak `agrilink`. MS7 utilise Eureka, MS1 et MS3. Conserver les variables locales et les volumes lors d’un redémarrage.

Sur cette pile déjà initialisée, utiliser PowerShell depuis `Backend/`. La Gateway copie un JAR précompilé. L’option `--no-deps` limite la reconstruction aux deux applications concernées.

```powershell
$dc = @('compose', '-p', 'agrilink29b', '-f', 'docker-compose.yml', '-f', 'compose.step29b.yml')
docker @dc config --quiet
docker @dc up -d --wait ms7-database
mvn -B -f api-gateway/pom.xml '-Dmaven.test.skip=true' package
if ($LASTEXITCODE -ne 0) { throw 'Échec de compilation de la Gateway' }
docker @dc up -d --build --no-deps api-gateway customer-relations-service
docker @dc ps customer-relations-service ms7-database api-gateway
Invoke-RestMethod http://localhost:3007/api/ms7/health
```

La surcharge [compose.step29b.yml](../compose.step29b.yml) définit MongoDB, les volumes `ms7-database` et `ms7-config`, ainsi que le contrôle de santé HTTP de MS7. Le service utilise `MONGODB_URI=mongodb://ms7-database:27017/agrilink_customer_db`, `EUREKA_HOST=eureka` et `SERVICE_HOST` et `SERVICE_NAME` à `customer-relations-service`. Voir [.env.example](.env.example) pour les paramètres de découverte et de délai, dont `MS3_SERVICE_NAME`, `MS3_TIMEOUT_MS` et l’URL de secours facultative `MS3_BASE_URL`.

Vérifier l’état `healthy` dans Compose et `UP` dans [Eureka](http://localhost:8761/). Le [Swagger de MS7](http://localhost:3007/api/ms7/docs) est accessible directement. Le contrôle de santé confirme que le serveur HTTP répond, sans tester chaque dépendance.

## Utilisation dans Angular

Depuis `Frontend/agrilink-frontend`, lancer `npm ci` à la première installation puis `npm start`. Se connecter avec un compte `CLIENT`. L’intercepteur ajoute le Bearer aux appels vers la Gateway.

1. Ouvrir [Réclamations](http://localhost:4200/reclamations) dans le menu du compte ou choisir **Signaler un problème** sur `/commandes/:id`. Le paramètre `?commandeId=` présélectionne la commande si elle appartient à l’historique du client.
2. Dans **Mes réclamations**, saisir le sujet et la description, puis sélectionner la réclamation pour consulter les messages ou répondre tant qu’elle reste ouverte aux échanges.
3. Dans **Avis agriculteurs**, choisir la commande, saisir l’UUID de l’agriculteur, donner une note et éventuellement un commentaire. La recherche affiche les avis et la moyenne. L’auteur peut modifier ou supprimer son avis.

## Vérifications réalisées aux étapes 32B et 32C

| Périmètre | Résultat observé |
|---|---|
| Tests automatisés MS7 | **58/58 réussis** — 46 tests unitaires et 12 tests HTTP avec services simulés. |
| Docker et Eureka | MS7 sain, cinq services actifs dans Eureka. Santé directe et via Gateway avec JWT vérifiée. |
| Gateway réelle sur le port 9000 | Prévol CORS `200`, création sans JWT `401`, profil et réclamations personnelles `200`. Aucun en-tête d’identité personnalisé. |
| Réclamations et messages | Création sur commande détenue `201`, commande absente ou étrangère `404`, ajout de message `201`, lecture `200`, accès étranger `403`. |
| Avis | Création `201`, doublon `409`, commande étrangère `404`, liste et moyenne `200`, modification par l’auteur `200`, suppression `204`, modification ou suppression par un tiers `403`. |
| Angular | Compilation de production réussie après les étapes 32C-1 et 32C-2. |

Le cas MS3 indisponible (`503`) a été vérifié en conditions réelles pour les réclamations à l’étape 29C-A et par simulation pour les avis.

## Limites actuelles

- Le catalogue MS2 n’est pas connecté. L’UUID de démonstration se remplace manuellement. MS7 vérifie la propriété de la commande, sans vérifier le rattachement de l’agriculteur à ses produits.
- Le rôle `AGRICULTEUR` donne accès à toutes les réclamations, sans filtrage par exploitation.
- La Gateway impose une authentification même pour les lectures d’avis et la santé accessibles publiquement sur le port 3007.
- Le parcours complet de `/reclamations` dans un navigateur reste à vérifier manuellement.

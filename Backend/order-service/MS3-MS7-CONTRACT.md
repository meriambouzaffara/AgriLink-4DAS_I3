# Contrat synchrone MS7 → MS3 : validation d'une réclamation

## Portée et décision

Avant d'enregistrer une réclamation, MS7 doit vérifier que la commande existe et appartient au client authentifié. MS3 reste la source de vérité des commandes. La route existante `GET /api/orders/{id}` suffit : elle contrôle déjà la propriété à partir du profil MS1 obtenu par OpenFeign avec le Bearer reçu. Aucune nouvelle route, migration ou conversion d'identifiant n'est nécessaire côté MS3.

Ce document prépare l'appel MS7. **Le code MS7 actuel n'appelle pas MS3 ; l'échange de bout en bout n'est pas encore opérationnel.** Aucune règle de statut (par exemple « livraison obligatoire ») n'est ajoutée à ce contrat : le besoin confirmé porte sur l'existence et la propriété.

## Identifiants et authentification

| Champ | Format | Utilisation |
|---|---|---|
| `commande.id` / `OrderResponse.id` | `Long` positif, envoyé en chemin comme chaîne décimale | `CreateComplaintDto.commandeId` et `GET /api/orders/{id}`. Conserver la chaîne dans MS7 ; ne pas la convertir en `number` JavaScript. |
| `commande.client_id` / `OrderResponse.clientId` | `Long` positif | Profil MS1 `UserResponse.id` vérifié par MS3. MS7 ne doit pas en déduire un UUID. |
| `commande.external_order_id` / `OrderResponse.externalOrderId` | UUID canonique | Référence permanente des événements MS3–MS4. Ce n'est pas l'identifiant de la route REST utilisée ici. |
| `UserResponse.keycloakId` | UUID canonique en chaîne | Identité externe du client dans MS1 et référence `clientId` de MS7. Ce n'est pas `commande.client_id`. |

Le profil Spring **`integration`** de MS3 est obligatoire pour cette vérification. MS7 transmet le Bearer original du client dans `Authorization`; MS3 appelle `GET /api/ms1/users/me` via le service Eureka `user-management-service`, exige un profil `CLIENT` et `ACTIVE`, puis compare le `Long` MS1 du client à `commande.client_id`. `X-Customer-Id`, `x-utilisateur-id`, `x-utilisateur-role` et `CreateComplaintDto.clientId` ne prouvent pas la propriété. Le profil `dev-mock` accepte un en-tête de développement et ne convient pas à cette intégration.

## Requête et réponse MS3

```http
GET /api/orders/42 HTTP/1.1
Authorization: Bearer <jeton Keycloak du client>
Accept: application/json
```

Réponse `200` (exemple abrégé ; `lignes` contient les lignes et prix figés) :

```json
{
  "id": 42,
  "clientId": 12,
  "dateCommande": "2026-12-10T12:00:00",
  "montantTotal": 65.000,
  "statut": "CONFIRMED",
  "lignes": [],
  "externalOrderId": "7f72392a-92b4-43ef-b928-8311576b1001"
}
```

MS7 peut enregistrer `commandeId: "42"` seulement après ce `200`. Il ne doit pas utiliser `clientId` du corps MS3 comme référence externe MS7. Un `404` couvre aussi bien une commande inexistante qu'une commande appartenant à un autre client. L'échec doit empêcher la sauvegarde de la réclamation.

| Statut MS3 | Signification pour MS7 |
|---|---|
| `200` | Commande trouvée et appartenant au client du Bearer ; poursuivre si les autres validations MS7 réussissent. |
| `400` | Identifiant de chemin invalide, non décimal ou hors plage `Long` ; rejeter la requête. |
| `401` | Bearer absent, mal formé, rejeté par MS1, ou profil non `CLIENT`/non `ACTIVE` ; ne pas sauvegarder. |
| `404` | Commande absente ou étrangère ; ne pas révéler laquelle des deux conditions s'applique. |
| `503` | MS1 indisponible depuis MS3 ; ne pas sauvegarder. |

Les erreurs MS3 suivent `{"timestamp":"...","status":404,"error":"Not Found","message":"Order 42 not found","path":"/api/orders/42","fieldErrors":{}}`. Pour MS7, une absence de MS3 dans Eureka, un délai dépassé, une erreur réseau ou une réponse MS3 `5xx` doivent devenir un `503` côté MS7, sans créer de réclamation. Le Gateway `main` n'a actuellement aucune route MS3 ; MS7 doit joindre MS3 par découverte Eureka ou URL de secours configurée, comme son intégration MS1.

## Modifications à réaliser par le développeur MS7

Sur le `main` actuel, `ComplaintsController.creerReclamation` n'extrait pas `Authorization`, `ComplaintsService.creerReclamation` sauvegarde sans consulter MS3, et `UtilisateurGuard` fait confiance aux en-têtes `x-utilisateur-id` et `x-utilisateur-role`. Le Gateway vérifie le JWT mais ne remplace pas ces en-têtes. Le contrôle MS3 ne doit donc pas se substituer à la vérification de l'identité MS7 ; les autres routes de réclamation fondées sur ces en-têtes demandent également une protection avant exposition publique.

1. Ajouter un client NestJS `OrderManagementService` sur le modèle de `UserManagementService` : `EurekaService.getServiceBaseUrl('ORDER-SERVICE')` (nom configurable par `MS3_SERVICE_NAME`), secours `MS3_BASE_URL` si configuré, délai positif `MS3_TIMEOUT_MS` avec `AbortController`, `GET` JSON et `Authorization: Bearer <jeton reçu>`. Aucun jeton de service : la route MS3 vérifie le **client** propriétaire.
2. Sur `POST /api/ms7/complaints`, extraire et transmettre le Bearer à `ComplaintsService.creerReclamation`. Avant toute écriture, appeler `UserManagementService.getCurrentUserProfile(bearer)` : exiger `CLIENT`, `ACTIVE` et un `keycloakId` UUID valide ; comparer `dto.clientId` à ce `keycloakId`. Si les en-têtes de `UtilisateurGuard` restent requis, vérifier aussi leur identité et rôle contre ce profil, sans les considérer comme preuve autonome. La sécurisation du guard pour toutes les routes MS7 reste nécessaire.
3. Valider `dto.commandeId` comme représentation décimale positive d'un `Long` Java (`1` à `9223372036854775807`), puis appeler `GET /api/orders/${encodeURIComponent(dto.commandeId)}`. Le décorateur MS7 `@IsExternalId()` accepte actuellement d'autres chaînes et ne suffit pas. Conserver `commandeId` comme chaîne ; ne pas utiliser `externalOrderId` UUID à sa place.
4. Ne sauvegarder la réclamation qu'après les contrôles MS1 et MS3. Propager `400`/`401`/`404` selon le tableau ; transformer absence du service, timeout et `5xx` en `503`. Ne pas réessayer une écriture déjà acceptée. Ajouter des tests MS7 pour `200`, `400`, `401`, `404` et `503`, dont une identité d'en-tête falsifiée et un MS3 inaccessible.

Le `main` contient `EurekaService` et `UserManagementService.getCurrentUserProfile`. La branche `ms7` est plus ancienne et ne contient pas encore ce chemin MS1/Eureka : partir du `main` actuel pour la coordination, sans copier les anciennes versions de ces fichiers.

## Démonstration manuelle sur données isolées

1. Démarrer MS1 et MS3 avec le profil `integration`, Eureka et une **base de démonstration distincte** dont le schéma est déjà initialisé (`ddl-auto=validate`). Ne pas activer `dev-mock` ni utiliser les données métier existantes.
2. Créer deux clients de démonstration MS1 et une commande de démonstration appartenant au premier. Noter son `id` décimal et obtenir les Bearer des deux clients sans les enregistrer dans le dépôt.
3. Avec le premier Bearer, appeler `GET /api/orders/{id}` : attendre `200` et le même `id`. Avec le second Bearer, attendre `404`. Avec un autre ID inexistant, attendre aussi `404`.
4. Tester sans Bearer, avec Bearer invalide et avec ID non décimal : attendre respectivement `401`, `401` et `400`. Arrêter MS1 pour vérifier `503` depuis MS3, puis le redémarrer.
5. Après intégration MS7, appeler `POST /api/ms7/complaints` avec `commandeId` décimal et `clientId` égal au `keycloakId` vérifié ; contrôler que seul le cas propriétaire crée une réclamation. Arrêter MS3 pour vérifier le `503` côté MS7 et l'absence de nouvelle réclamation.

L'essai final doit être réalisé avec les vrais services MS1, MS3 et MS7 et sans modification des enregistrements ou volumes existants.

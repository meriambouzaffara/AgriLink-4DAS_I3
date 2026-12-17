# Collection Postman — MS1 & Communications (MS4 / MS2)

Ce dossier contient la collection et l'environnement Postman pour tester l'ensemble des API de **User Management (MS1)** ainsi que ses communications avec **Delivery Management (MS4)** et **Agricultural Management (MS2)**.

## Fichiers

- `AgriLink_MS1_Integration.postman_collection.json` : collection Postman v2.1.0 organisée en 7 dossiers (`0` à `6`) avec scripts de tests automatisés (`pm.test`) et sauvegarde automatique des tokens et identifiants.
- `AgriLink_Local.postman_environment.json` : environnement local (`ms1Url=http://localhost:8083`, `ms2Url=http://localhost:8082`, `ms4Url=http://localhost:8084`, `keycloakUrl=http://localhost:8081`).

## Prérequis de démarrage

1. **Keycloak** (`http://localhost:8081`, realm `agrilink`, client `agrilink-frontend`)
2. **Eureka Server** (`http://localhost:8761`)
3. **RabbitMQ** (`localhost:5672`, pour les scénarios asynchrone MS1 → MS2)
4. **MySQL** (pour MS4 `delivery_db`)
5. **MS1 (`user-management-service`, port `8083`)** avec `KEYCLOAK_ADMIN_CLIENT_SECRET` configuré
6. **MS2 (`agricultural-management-service`, port `8082`)**
7. **MS4 (`delivery-service`, port `8084`)**

## Importation dans Postman

1. Ouvre Postman et clique sur **Import**.
2. Sélectionne les deux fichiers du dossier `user-management-service/postman/` :
   - `AgriLink_MS1_Integration.postman_collection.json`
   - `AgriLink_Local.postman_environment.json`
3. En haut à droite de Postman, sélectionne l'environnement **`AgriLink - Local Environment`**.
4. Renseigne les variables `ADMIN_USERNAME` et `ADMIN_PASSWORD` dans l'environnement avec les identifiants d'un compte ayant le rôle `ADMIN` dans Keycloak.

## Ordre d'exécution recommandé

1. **Dossier `1. MS1 - Inscription publique (sans JWT)`** : crée les comptes `CLIENT`, `AGRICULTEUR` et `TRANSPORTEUR` (leurs `id` H2 et `keycloakId` sont enregistrés automatiquement).
2. **Dossier `0. Authentification Keycloak`** : génère `ADMIN_TOKEN`, `CLIENT_TOKEN` et `AGRI_TOKEN`.
3. **Dossiers `2`, `3` et `4`** : teste tous les endpoints de MS1 (profil `/me`, administration, résumé interne `/keycloak/{keycloakId}` et contrôles 401/403/404).
   - *Note : exécute `3.10` (suppression) uniquement en dernier si tu veux conserver les comptes créés.*
4. **Dossier `5. Communication synchrone MS1 <-> MS4`** : crée une livraison, affecte le transporteur, vérifie le refus `409` (ou `503` si MS4 est arrêté), clôture la livraison puis vérifie la désactivation `200` et la réactivation.
5. **Dossier `6. Communication synchrone MS1 <-> MS2`** : vérifie `/api/ms1/users/me` (contrat `UserMS1ResponseDTO` utilisé par `UserManagementClient`), crée un produit, une récolte et une offre publiée dans MS2 (avec `X-User-Id` et `X-User-Role`), puis teste la suspension/republication lors de la désactivation/réactivation de l'agriculteur.

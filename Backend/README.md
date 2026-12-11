# MS6 — Quality & Certification Management

## 1. Présentation

MS6 est le microservice AgriLink responsable de la gestion de la qualité des récoltes agricoles, du suivi des certifications et de la génération des rapports PDF.

Il permet au responsable qualité de gérer les contrôles effectués sur les récoltes, de suivre les certifications et de consulter les rapports générés.

## 2. Fonctionnalités principales

### Gestion des contrôles qualité
- Créer et modifier un contrôle qualité.
- Terminer un contrôle avec une décision : `CONFORME` ou `NON_CONFORME`.
- Annuler un contrôle en cours.
- Consulter les contrôles et l'historique d'une récolte.

### Gestion des certifications
- Créer et modifier une certification.
- Vérifier l'unicité du numéro de certification.
- Consulter et rechercher les certifications.
- Suivre les statuts : `VALIDEE`, `EXPIREE`, `ARCHIVEE`.
- Archiver une certification.

### Gestion des rapports
- Générer des rapports à partir des contrôles qualité ou des certifications.
- Consulter les rapports enregistrés.
- Télécharger les rapports au format PDF.

## 3. Architecture et communication

MS6 fait partie de l'architecture microservices d'AgriLink.

- **API Gateway (port 9000) :** point d'entrée des requêtes du frontend. Elle assure le routage vers les microservices concernés.
- **Eureka (port 8761) :** permet l'enregistrement et la découverte des microservices.
- **MS2 (port 8082) :** gère les récoltes. MS6 communique avec lui grâce à OpenFeign (`RecolteClient`) pour vérifier l'existence d'une récolte lors de la création d'un contrôle qualité.
- **RabbitMQ :** permet l'envoi asynchrone de notifications lors de la création d'une certification. Le consumer situé dans MS2 reçoit le message.

MS6 possède ses propres API REST sur le port `8086`. Il stocke `recolteId` (UUID) et `idResponsable` (Long) comme références externes et ne gère pas directement les récoltes ou les responsables.

## 4. Architecture du code

Le projet suit une architecture en couches :

| Package | Responsabilité |
|---|---|
| `controllers` | Recevoir les requêtes HTTP et appeler les services. |
| `services` | Appliquer les règles métier et coordonner les traitements. |
| `repository` | Accéder aux données avec Spring Data JPA. |
| `entity` | Représenter les données persistées. |
| `dto` | Définir les données échangées avec les clients. |
| `mapper` | Convertir les DTO et les entités avec MapStruct. |
| `enums` | Définir les types et les statuts métier. |
| `exception` | Gérer les exceptions et les erreurs. |
| `configuration` | Configurer le stockage des fichiers et RabbitMQ. |
| `openfeign` | Communiquer avec les autres microservices. |
| `producer` | Envoyer les messages RabbitMQ. |

Flux principal :

`Client / Frontend → API Gateway → Controller → Service → Repository → H2`

Le service peut également communiquer avec MS2 via OpenFeign, envoyer des messages via RabbitMQ ou générer des PDF.

## 5. Entités principales

| Entité | Description |
|---|---|
| `ControleQualite` | Représente un contrôle effectué sur une récolte. |
| `Certification` | Représente une certification agricole associée à une récolte. |
| `Rapport` | Représente un rapport généré à partir de contrôles ou de certifications. |

## 6. Règles métier essentielles

### Contrôles qualité

Les statuts possibles sont :
- `EN_COURS`
- `TERMINE`
- `ANNULE`

Règles :
- Un nouveau contrôle commence en `EN_COURS`.
- Une décision (`CONFORME` ou `NON_CONFORME`) est obligatoire pour terminer le contrôle.
- Seul un contrôle en cours peut être terminé ou annulé.
- Un contrôle terminé ou annulé n'est pas supprimé et reste consultable dans l'historique.

Types de contrôle : `RECEPTION`, `STOCKAGE`, `AVANT_COMMERCIALISATION`, `EXPEDITION`.

### Certifications

Les statuts possibles sont :
- `VALIDEE`
- `EXPIREE`
- `ARCHIVEE`

Règles :
- Le numéro de certification doit être unique.
- La date d'expiration ne peut pas être antérieure à la date de délivrance.
- Une certification archivée ne peut plus être modifiée ni réactivée.
- Le statut est recalculé lors de la modification selon la date d'expiration.

**Limite actuelle :** aucune tâche planifiée d'expiration automatique quotidienne n'est confirmée.

## 7. Principales API REST

Base URL MS6 : `http://localhost:8086`

### Contrôles qualité

| Méthode | Endpoint | Description |
|---|---|---|
| POST | `/api/qualite-agricole/controles` | Créer un contrôle |
| GET | `/api/qualite-agricole/controles` | Lister les contrôles |
| GET | `/api/qualite-agricole/controles/{id}` | Consulter un contrôle |
| PUT | `/api/qualite-agricole/controles/{id}` | Modifier un contrôle |
| PATCH | `/api/qualite-agricole/controles/{id}/statut` | Terminer un contrôle |
| PATCH | `/api/qualite-agricole/controles/{id}/annulation` | Annuler un contrôle |
| GET | `/api/qualite-agricole/controles/historique?recolteId={UUID}` | Consulter l'historique d'une récolte |

### Certifications

| Méthode | Endpoint | Description |
|---|---|---|
| POST | `/api/qualite-agricole/certifications` | Créer une certification |
| GET | `/api/qualite-agricole/certifications` | Lister les certifications |
| GET | `/api/qualite-agricole/certifications/{id}` | Consulter une certification |
| PUT | `/api/qualite-agricole/certifications/{id}` | Modifier une certification |
| PATCH | `/api/qualite-agricole/certifications/{id}/statut` | Modifier son statut |
| PATCH | `/api/qualite-agricole/certifications/{id}/archivage` | Archiver une certification |
| GET | `/api/qualite-agricole/certifications/recherche?nom={nom}` | Rechercher par nom |
| GET | `/api/qualite-agricole/certifications/recolte/{recolteId}` | Rechercher par récolte |

### Rapports

| Méthode | Endpoint | Description |
|---|---|---|
| POST | `/api/qualite-agricole/rapports/controles-qualite` | Générer un rapport de contrôles |
| POST | `/api/qualite-agricole/rapports/certifications` | Générer un rapport de certifications |
| GET | `/api/qualite-agricole/rapports` | Lister les rapports |
| GET | `/api/qualite-agricole/rapports/{id}` | Consulter un rapport |
| GET | `/api/qualite-agricole/rapports/responsable/{idResponsable}` | Lister les rapports d'un responsable |
| GET | `/api/qualite-agricole/rapports/{id}/telechargement` | Télécharger un rapport PDF |

## 8. Génération des rapports PDF

La génération des PDF est réalisée avec **OpenPDF**.

1. Le client transmet l'identifiant du responsable et les identifiants des contrôles ou certifications.
2. MS6 récupère les données correspondantes.
3. `RapportPdfService` génère le document PDF.
4. Le fichier est enregistré dans `uploads/rapports`.
5. Les métadonnées et les associations du rapport sont enregistrées dans H2.
6. Le client peut télécharger le document via l'API de téléchargement.

H2 conserve les informations du rapport, tandis que le fichier PDF est stocké sur le disque.

## 9. Gestion des exceptions

`GlobalExceptionHandler` centralise les erreurs et les transforme en réponses HTTP.

| Exception | Code HTTP | Signification |
|---|---:|---|
| `ResourceNotFoundException` | 404 | Ressource introuvable |
| `BusinessException` | 400 | Règle métier non respectée |
| `ServiceUnavailableException` | 503 | Service distant indisponible |
| Autre exception | 500 | Erreur interne |

## 10. Technologies utilisées

- Java 21
- Spring Boot 4.1.2
- Spring Web MVC
- Spring Data JPA / Hibernate
- H2
- MapStruct
- OpenPDF
- Springdoc OpenAPI / Swagger
- OpenFeign
- RabbitMQ
- Eureka Client
- Maven

## 11. Configuration et lancement

| Paramètre | Valeur |
|---|---|
| Nom du service | `quality-certification-service` |
| API Gateway | `http://localhost:9000` |
| MS2 | `http://localhost:8082` |
| MS6 | `http://localhost:8086` |
| Eureka Dashboard | `http://localhost:8761` |
| Eureka | `http://localhost:8761/eureka` |
| Enregistrement Eureka | `true` |
| Récupération du registre Eureka | `true` |
| Base H2 | `QualityCertification` |
| Utilisateur H2 | `chaima` |
| Mot de passe H2 | Vide |
| RabbitMQ | `localhost:5672` |
| Stockage PDF | `uploads/rapports` |

### Lancement

Depuis le dossier du microservice :

```bash
./mvnw spring-boot:run
```

### Interfaces utiles

- Swagger : `http://localhost:8086/swagger-ui.html`
- Console H2 : `http://localhost:8086/h2/`
- Actuator : `http://localhost:8086/actuator/health`
- Eureka : `http://localhost:8761`

## 12. Limites et améliorations

- L'authentification et les autorisations ne sont pas activées dans la configuration locale décrite.
- L'expiration automatique quotidienne des certifications reste à implémenter ou à confirmer.
- Le consumer RabbitMQ de MS2 affiche actuellement les notifications reçues.
- Les tests automatisés doivent être complétés.

## Responsable

MS6 — Quality & Certification Service (AgriLink)

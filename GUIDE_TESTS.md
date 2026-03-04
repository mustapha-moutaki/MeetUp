# 🧪 CONFERENCEHUB - GUIDE DE TEST COMPLET DE A À Z

Ce guide a pour but de vous accompagner à travers toutes les étapes pour vérifier le bon fonctionnement du micro-projet **ConferenceHub** en abordant chaque partie métier, chaque base de données et chaque microservice de l'architecture.

Vous aurez besoin de :
- L'outil de requêtes **Postman** (recommandé), ou d'un terminal avec **cURL**.
- Un client de base de données comme **DBeaver**, **MySQL Workbench**, ou simplement la ligne de commande MySQL.

---

## 🟢 Étape 1 : Vérification de l'Infrastructure

Assurez-vous que l'ensemble des conteneurs a bien été démarré avec succès par votre commande `docker compose up -d --build`.

**1. Vérifier les conteneurs :**
Dans votre terminal :
```bash
docker compose ps
```
Tous les conteneurs (MySQL, Kafka, Zookeeper, Eureka, Gateway, Keycloak, Keynote, Conference, Notification, Zipkin, Prometheus, Grafana) doivent avoir le statut `Up`.

**2. Vérifier les bases de données (Isolations par service) :**
Ouvrez votre client SQL et connectez-vous au serveur de base de données :
- **Hôte** : `localhost`
- **Port** : `3306`
- **Utilisateur** : `root`
- **Mot de passe** : `root`

> **✅ Ce que vous devez voir :**
> Spring Boot (lors de son lancement) a automatiquement créé **4 bases de données isolées** :
> 1. `conference_db`
> 2. `keycloak_db`
> 3. `keynote_db`
> 4. `notification_db`

---

## 🔐 Étape 2 : S'authentifier auprès de Keycloak

Comme les routes des microservices sont protégées avec `@PreAuthorize`, vous ne pourrez rien manipuler sans **Jeton d'Authentification (JWT)**.

Dans Postman, effectuez une requête pour récupérer un jeton pour le compte **Management** ou **Administrateur**.

### Obtenir le jeton MANAGER (pour créer Keynotes et Conférences)
- **Méthode** : `POST`
- **URL** : `http://localhost:8084/realms/conferencehub/protocol/openid-connect/token` 
*(Notez le port **8084** si c'est celui mappé dans votre Docker)*
- **Body** (Type: `x-www-form-urlencoded`) :
  - `client_id` : `conferencehub-client`
  - `grant_type` : `password`
  - `username` : `manager`
  - `password` : `manager`

> **Action Requise :**
> Cherchez le paramètre `access_token` dans la réponse JSON. Vous devrez copier cette longue chaîne de caractères pour les étapes suivantes en la fournissant dans l'onglet `Authorization` > Type `Bearer Token` de Postman pour chaque requête !

---

## 🎤 Étape 3 : Tester le `keynote-service`

Le **Manager** ajoute d'abord les intervenants (Keynotes).
- **URL via Gateway** : `http://localhost:8080/api/keynotes`
- **Méthode** : `POST`
- **Auth** : Bearer Token (Jeton Manager)

**Payload JSON :**
```json
{
  "nom": "Dupont",
  "prenom": "Jean",
  "email": "jean.dupont@test.com",
  "fonction": "DevOps Evangéliste"
}
```

> **✅ Ce qu'il faut vérifier :**
> 1. Vous recevez un statut `201 Created` avec l'ID du keynote.
> 2. Allez dans DBeaver, dans `keynote_db` > Table `keynotes` : la ligne est bien ajoutée.
> 3. En arrière-plan, un événement `KEYNOTE_CREATED` a été envoyé à Kafka ! (Explication à l'étape Notification).

---

## 📅 Étape 4 : Tester le `conference-service`

### 4.1. Créer une Conférence
Le **Manager** crée une conférence et y associe le Keynote que vous venez de créer à l'Étape 3 (en fournissant son ID dans la liste `keynoteIds`).

- **URL** : `http://localhost:8080/api/conferences`
- **Méthode** : `POST`
- **Auth** : Bearer Token (Jeton Manager)

**Payload JSON :**
```json
{
  "titre": "L'avenir des Microservices",
  "type": "ACADEMIQUE",
  "date": "2026-06-15",
  "duree": 90,
  "keynoteIds": [1]
}
```

> **✅ Ce qu'il faut vérifier :**
> 1. Vous recevez un statut `201 Created`. Notez l'ID de la conférence (généralement `1`).
> 2. Regardez dans `conference_db` > Table `conferences` : le nombre d'inscrits à ce stade est de `0` et le score est `0.0`.

---

### 4.2 Tester la Résilience avec OpenFeign : Refus de Suppression 

Que se passe-t-il si j'essaie de supprimer un Keynote utilisé dans votre nouvelle conférence ? Essayons !

- **URL** : `http://localhost:8080/api/keynotes/1`
- **Méthode** : `DELETE`
- **Auth** : Bearer Token (Jeton Admin ou Manager)

> **✅ Ce qu'il faut vérifier :**
> Vous devez recevoir un **Code Erreur 409 (Conflict)** (ou équivalent) de la part du `keynote-service`.
> **Pourquoi ?** Car son appel interne OpenFeign en direction du `conference-service` l'a alerté que ce Keynote existe déjà dans une ou plusieurs conférences. La relation stricte inter-bases est respectée !

---

## 🚀 Étape 5 : Fonctionnalités Utilisateurs (Inscriptions et Reviews)

Pour s'inscrire, il faut jouer le rôle d'utilisateur standard.
Retournez à l'Étape 2 pour **générer un nouveau Token**, cette fois-ci avec `username: user` et `password: user`.

### 5.1. S'inscrire à la conférence
- **URL** : `http://localhost:8080/api/conferences/1/inscriptions`
- **Méthode** : `POST`
- **Auth** : Bearer Token (Jeton User)

**Payload JSON :**
```json
{
  "participantNom": "User Regular",
  "participantEmail": "user@conferencehub.com"
}
```
> **✅ Ce qu'il faut vérifier :**
> 1. Vous êtes inscrit avec le statut `201 Created`.
> 2. Si vous ouvrez DBeaver > `conference_db` > Table `conferences` et que vous actualisez : le champ `nombre_inscrits` est automatiquement passé à `1` !

### 5.2. Soumettre une Review
- **URL** : `http://localhost:8080/api/conferences/1/reviews`
- **Méthode** : `POST`
- **Auth** : Bearer Token (Jeton User)

**Payload JSON :**
```json
{
  "texte": "Conférence excellente, sujet très maîtrisé !",
  "stars": 5
}
```
> **✅ Ce qu'il faut vérifier :**
> 1. Vous ne fournissez pas d'email dans le JSON ! Pourquoi ? Le code extrait votre identité **directement et sécuritairement depuis le Bearer Token**.
> 2. Dans DBeaver > `conference_db` > Table `conferences` : le champ `score` vient d'être automatiquement recalculé (`5.0`). Si vous rentrez une autre review avec 3 étoiles, le score de la conférence descendra automatiquement à `4.0` !

---

## 🔔 Étape 6 : Tester Kafka (Notification-Service)

À chaque fois que vous avez effectué les actions des étapes `3`, `4.1`, `5.1` et `5.2`, les services ont émis silencieusement des messages vers les topics d'Hélicoptère (Kafka). Le **notification-service** s'est réveillé pour les consommer.

**Vérification de la base de données Notifications :**
Ouvrez DBeaver, dirigez-vous dans `notification_db` et ouvrez la table `notifications`.

> **✅ Magie Attendue :**
> Vous retrouverez à l'intérieur **au moins 4 lignes automatiques** créées sans que vous n'ayez jamais appelé `/api/notifications` !
> 1. Un email ("Votre profil a été créé") pour "jean.dupont@test.com" (`KEYNOTE_CREATED`)
> 2. Un email global prévenant de l'arrivée de la "L'avenir des Microservices" (`CONFERENCE_CREATED`)
> 3. Un email de "Confirmation d'inscription" parti chez "user@conferencehub.com" (`PARTICIPANT_REGISTERED`)
> 4. Une notification d'évaluation sur "keynotes_conf1@conferencehub.com" (`REVIEW_SUBMITTED`).

---

## 👁️ Étape 7 : Composants Transverses et Observabilité

### 7.1. Découverte (Eureka)
- Ouvrez votre navigateur sur **`http://localhost:8761`**
- Vérifiez sous *Instances currently registered with Eureka* : Vous devez apercevoir `API-GATEWAY`, `CONFIG-SERVICE`, `CONFERENCE-SERVICE`, `KEYNOTE-SERVICE` et `NOTIFICATION-SERVICE`.

### 7.2. Monitoring & Tracing (Zipkin)
- Ouvrez votre navigateur sur **`http://localhost:9411`**
- Cliquez sur "Run Query".
- Vous visualiserez toute la traçabilité de requêtes que vous avez effectuées : du Gateway, à la validation de la sécurité, aux appels de Feign client Inter-rest et aux envois sur Kafka !

### 7.3. Métriques (Grafana & Prometheus)
- Prometheus gratte vos metrics actuator automatiquement !
- Ouvrez **`http://localhost:3000`** (admin / admin).
- Dans les connexions Data Sources (`Prometheus`), l'URL interne `http://prometheus:9090` est déjà câblée.
- Importez un Dashboard Spring Boot de la communauté.

---

🎉 **Félicitations, vous venez de valider 100% de la spécification technique et métier attendue dans le projet !** Tout est stable.

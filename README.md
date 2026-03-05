# 🎤 ConferenceHub — Guide de Test (Version Allégée)

Bienvenue sur le guide de test de **ConferenceHub**. Suite au nettoyage du projet (suppression des Inscriptions, Reviews et Monitoring), ce document se concentre sur les fonctionnalités cœurs : **Keynotes**, **Conférences** et **Notifications asynchrones**.

---

## 🚀 Lancement Rapide

Assurez-vous d'être à la racine du projet, puis lancez toute l'infrastructure :

```bash
docker compose up -d --build
```

---

## 🔐 1. Authentification (Keycloak)

Toutes les routes sont protégées. Vous devez récupérer un jeton JWT pour interagir avec les API.

- **URL** : `http://localhost:8084/realms/conferencehub/protocol/openid-connect/token`
- **Méthode** : `POST`
- **Body** (Type: `x-www-form-urlencoded`) :
  - `client_id` : `conferencehub-client`
  - `grant_type` : `password`
  - `username` : `manager`
  - `password` : `manager`

> **Note** : Copiez la valeur de `access_token` pour l'utiliser en tant que `Bearer Token` dans vos prochaines requêtes.

---

## 👤 2. Gestion des Intervenants (Keynote Service)

Le `keynote-service` permet de gérer les experts qui interviennent dans les conférences.

### Créer un Keynote
- **POST** `http://localhost:8080/api/keynotes`
- **Payload** :
```json
{
  "nom": "Alami",
  "prenom": "Mohamed",
  "email": "m.alami@tech.ma",
  "fonction": "Architecte Cloud"
}
```
*Vérification : Un ID (ex: 1) vous est retourné.*

---

## 📅 3. Gestion des Conférences (Conference Service)

Le `conference-service` communique avec le `keynote-service` via **Feign** pour valider l'existence des intervenants.

### Créer une Conférence
- **POST** `http://localhost:8080/api/conferences`
- **Payload** :
```json
{
  "titre": "L'avenir des Microservices",
  "type": "ACADEMIQUE",
  "date": "2026-06-15",
  "duree": 90,
  "keynoteIds": [1]
}
```

### ✅ Tests de Validation & Intégrité
1. **Validation Feign** : Essayez de créer une conférence avec un `keynoteIds: [999]`. L'API doit retourner une erreur car le keynote n'existe pas.
2. **Protection contre la suppression** : Essayez de supprimer le keynote 1 (`DELETE /api/keynotes/1`). Le service doit refuser car il est lié à une conférence.

---

## 🔔 4. Flux Événementiel (Notification Service)

Le `notification-service` ne possède pas d'API d'écriture, il écoute **Kafka**.

### Vérifier les Notifications
À chaque création de Keynote ou de Conférence, un message est envoyé dans Kafka. Le service de notification le consomme automatiquement.

**Vérification en Base de Données :**
Connectez-vous à MySQL (`root`/`root`) sur le port `3306` :
```sql
USE notification_db;
SELECT * FROM notifications;
```
Vous devriez voir des messages du type : 
- *"Bienvenue Mohamed !"* (Suite à la création du Keynote)
- *"Nouvelle Conférence Créée"* (Suite à la création de la Conférence)

---

## 🛠️ Infrastructure Technique

- **Eureka (Discovery)** : [http://localhost:8761](http://localhost:8761) - Vérifiez que tous les services sont `UP`.
- **Config Server** : [http://localhost:8888/application/default](http://localhost:8888/application/default)
- **API Gateway** : Point d'entrée unique sur le port `8080`.

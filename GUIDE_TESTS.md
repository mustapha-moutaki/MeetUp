# 🧪 GUIDE DE TEST - CONFERENCEHUB (Version Nettoyée)

Ce guide permet de tester la stack technique **ConferenceHub** après la phase de nettoyage (suppression des inscriptions, reviews et du monitoring).

---

## 🟢 Étape 1 : Statut du Cluster
Vérifiez que vos services tournent correctement :
```bash
docker compose ps
```
Services indispensables : `mysql`, `kafka`, `zookeeper`, `keycloak`, `discovery-service`, `config-service`, `api-gateway`, `keynote-service`, `conference-service`, `notification-service`.

---

## 🔐 Étape 2 : Authentification
Toutes les requêtes suivantes nécessitent un `Bearer Token`.

- **URL** : `http://localhost:8084/realms/conferencehub/protocol/openid-connect/token`
- **Méthode** : `POST` (Body x-www-form-urlencoded)
- **Params** : `client_id=conferencehub-client`, `grant_type=password`, `username=manager`, `password=manager`

---

## 🎤 Étape 3 : Keynote Service (Intervenants)
Ajoutons un intervenant pour valider la chaîne.

- **POST** `http://localhost:8080/api/keynotes`
- **Auth** : Bearer Token
- **JSON Body** :
```json
{
  "nom": "Dupont",
  "prenom": "Jean",
  "email": "jean.dupont@tech.com",
  "fonction": "Expert Kafka"
}
```
*Vérifiez dans la base `keynote_db` table `keynotes` que l'entrée existe.*

---

## 📅 Étape 4 : Conference Service (Relations)
Ici, nous testons la communication synchrone via **Feign**.

### 4.1 Test de création valide
- **POST** `http://localhost:8080/api/conferences`
- **JSON Body** :
```json
{
  "titre": "Masterclass Kafka",
  "type": "ACADEMIQUE",
  "date": "2026-06-15",
  "duree": 120,
  "keynoteIds": [1]
}
```

### 4.2 Test de validation Feign (Erreur attendue)
Essayez de créer une conférence avec un ID qui n'existe pas :
- **keynoteIds**: `[999]`
- **Attente** : Le service doit renvoyer une erreur `400` ou `500` avec le message *"le keynote de l'id 999 n'existe pas"*.

### 4.3 Test d'intégrité inter-service
Essayez de supprimer le keynote utilisé :
- **DELETE** `http://localhost:8080/api/keynotes/1`
- **Attente** : Erreur *"Ce keynote est lié à une conférence et ne peut pas être supprimé."* (Vérifié via Feign).

---

## 🔔 Étape 5 : Notification Service (Kafka)
Vérifions que les événements circulent.

Ouvrez une session MySQL (via terminal ou DBeaver) :
```sql
SELECT * FROM notification_db.notifications;
```
Vous devez voir des notifications générées automatiquement pour :
1. La création du keynote.
2. La création de la conférence.

---

## 📍 Étape 6 : Eureka Discovery
Vérifiez l'annuaire des services :
[http://localhost:8761](http://localhost:8761)

Tous les services métiers doivent y être inscrits.

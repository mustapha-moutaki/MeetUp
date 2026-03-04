# 🎤 ConferenceHub — Guide Complet de Développement

> **Guide pédagogique étape par étape** pour construire une application de gestion de conférences en architecture micro-services avec Spring Boot / Spring Cloud.

---

## 📋 Table des Matières

1. [Présentation du Projet](#-présentation-du-projet)
2. [Architecture Globale](#-architecture-globale)
3. [Communication entre Services](#-communication-entre-services)
4. [Ordre d'Implémentation Recommandé](#-ordre-dimplémentation-recommandé)
5. [Étape 1 — Projet Parent Maven](#étape-1--projet-parent-maven)
6. [Étape 2 — Discovery Service](#étape-2--discovery-service-eureka)
7. [Étape 3 — Config Service](#étape-3--config-service)
8. [Étape 4 — API Gateway](#étape-4--api-gateway)
9. [Étape 5 — Keynote Service](#étape-5--keynote-service)
10. [Étape 6 — Conference Service](#étape-6--conference-service)
11. [Étape 7 — Notification Service](#étape-7--notification-service)
12. [Étape 8 — Sécurité Keycloak](#étape-8--sécurité-keycloak)
13. [Étape 9 — Monitoring](#étape-9--monitoring)
14. [Étape 10 — Docker & Déploiement](#étape-10--docker--déploiement)
15. [Roadmap de Développement](#-roadmap-de-développement)
16. [Checklist de Progression](#-checklist-de-progression)
17. [Conseils Pédagogiques](#-conseils-pédagogiques)

---

## 🎯 Présentation du Projet

### Objectif

ConferenceHub est une plateforme de **gestion de conférences**. Elle permet de :

- Gérer des **intervenants** (keynotes)
- Créer et gérer des **conférences**
- Envoyer des **notifications** automatiques via Kafka
- Sécuriser l'accès avec **Keycloak** (JWT / OAuth2)

### Rôle de chaque micro-service

| Service | Port | Rôle |
|---------|------|------|
| `discovery-service` | 8761 | Annuaire des services (Eureka). Chaque service s'inscrit ici. |
| `config-service` | 8888 | Serveur de configuration centralisée (Spring Cloud Config). |
| `api-gateway` | 8080 | Point d'entrée unique. Route les requêtes + valide le JWT. |
| `keynote-service` | 8081 | CRUD des intervenants. Publie des événements Kafka. |
| `conference-service` | 8082 | CRUD des conférences. Appelle keynote-service via Feign. Publie sur Kafka. |
| `notification-service` | 8083 | Consomme les événements Kafka et persiste les notifications. |

### Stack Technique

- **Spring Boot 3.2.6** + **Spring Cloud 2023.0.3**
- **Eureka** (discovery) + **Spring Cloud Gateway** (routing)
- **OpenFeign** (appels synchrones) + **Resilience4J** (résilience)
- **Apache Kafka** (événements asynchrones)
- **Keycloak** (authentification JWT / OAuth2)
- **MySQL** (base de données) + **Spring Data JPA**
- **Actuator + Prometheus + Grafana** (monitoring)
- **Zipkin** (tracing distribué)
- **Docker / Docker Compose** (déploiement)
- **OpenAPI / Swagger** (documentation API)

---

## 🏗 Architecture Globale

```
                    ┌──────────────┐
                    │   Keycloak   │
                    │  (Auth JWT)  │
                    └──────┬───────┘
                           │ valide JWT
                    ┌──────▼───────┐
   Client ────────► │  API Gateway │ ◄──── Swagger UI
                    │   (8080)     │
                    └──┬───┬───┬───┘
                       │   │   │
          ┌────────────┘   │   └────────────┐
          ▼                ▼                ▼
   ┌─────────────┐ ┌──────────────┐ ┌──────────────┐
   │   Keynote   │ │  Conference  │ │ Notification │
   │   Service   │ │   Service    │ │   Service    │
   │   (8081)    │ │   (8082)     │ │   (8083)     │
   └──────┬──────┘ └──┬───┬──────┘ └──────┬───────┘
          │           │   │               │
          │    Feign  │   │  Kafka        │ Kafka
          │◄──────────┘   │               │ (consomme)
          │               ▼               │
          │         ┌──────────┐          │
          └────────►│  Kafka   │◄─────────┘
           (publie) └──────────┘
```

---

## 🔄 Communication entre Services

### Communication Synchrone — OpenFeign

**Quand l'utiliser ?** Quand un service a **besoin immédiatement** de la réponse d'un autre service.

**Exemple :** `conference-service` appelle `keynote-service` pour récupérer les détails d'un intervenant.

```
conference-service ──── HTTP GET /api/keynotes/1 ────► keynote-service
                   ◄─── { nom: "Dupont", ... } ──────
```

**Avantage :** Simple, réponse immédiate.
**Risque :** Si keynote-service tombe, conference-service est bloqué → d'où **Resilience4J**.

### Communication Asynchrone — Apache Kafka

**Quand l'utiliser ?** Quand on veut **informer** un autre service sans attendre de réponse.

**Exemple :** Quand une conférence est créée, `conference-service` publie un événement sur Kafka. `notification-service` le consomme et envoie une notification.

```
conference-service ──── publie "CONFERENCE_CREATED" ────► [Kafka Topic]
                                                              │
notification-service ◄── consomme l'événement ────────────────┘
```

**Avantage :** Les services sont découplés. Si notification-service est en panne, l'événement attend dans Kafka.

---

## 📌 Ordre d'Implémentation Recommandé

```
1. Projet Parent Maven          ← structure du projet
2. discovery-service             ← pour que les services se trouvent
3. config-service                ← configuration centralisée
4. api-gateway                   ← point d'entrée unique
5. keynote-service               ← premier service métier (simple)
6. conference-service            ← service métier complexe (Feign + Kafka)
7. notification-service          ← consommateur Kafka
8. Sécurité Keycloak             ← protéger les endpoints
9. Monitoring                    ← Actuator + Prometheus + Grafana + Zipkin
10. Docker Compose               ← tout lancer ensemble
```

**Pourquoi cet ordre ?**
- On commence par l'**infrastructure** (discovery, config, gateway) car les services métier en ont besoin
- `keynote-service` est le plus **simple** → idéal pour apprendre
- `conference-service` dépend de keynote-service (Feign) → on le fait après
- `notification-service` consomme les événements des deux autres → en dernier
- La sécurité et le monitoring sont des **couches transversales** → à la fin

---

## Étape 1 — Projet Parent Maven

### But
Créer un POM parent qui regroupe tous les modules et centralise les versions des dépendances.

### Ce que vous avez déjà
Le fichier `pom.xml` à la racine est déjà configuré avec :
- Parent : `spring-boot-starter-parent:3.2.6`
- Spring Cloud : `2023.0.3`
- Resilience4J : `2.2.0`
- MapStruct : `1.5.5.Final`
- SpringDoc : `2.5.0`
- 6 modules déclarés

### ✅ Test avant de continuer
```bash
mvn validate
```
Doit passer sans erreur.

### ⚠️ Erreurs fréquentes
- Oublier de déclarer un module dans `<modules>`
- Version de Java incompatible (le projet utilise Java 17)

---

## Étape 2 — Discovery Service (Eureka)

### But
Créer un annuaire où chaque micro-service s'enregistre. Quand `conference-service` veut appeler `keynote-service`, il demande à Eureka l'adresse.

### Dépendances (déjà dans le pom.xml)
- `spring-cloud-starter-netflix-eureka-server`
- `spring-boot-starter-actuator`
- `micrometer-registry-prometheus`
- `micrometer-tracing-bridge-brave` + `zipkin-reporter-brave`

### Classes à créer

```
discovery-service/src/main/java/com/conferencehub/discovery/
└── DiscoveryServiceApplication.java     ← @EnableEurekaServer + @SpringBootApplication
```

### Configuration (application.yml)
```yaml
server:
  port: 8761
spring:
  application:
    name: discovery-service
eureka:
  client:
    register-with-eureka: false    # le serveur ne s'inscrit pas lui-même
    fetch-registry: false
```

### ✅ Test
1. Lancer le service : `mvn spring-boot:run`
2. Ouvrir `http://localhost:8761` → l'interface Eureka doit s'afficher
3. Aucun service inscrit pour l'instant → c'est normal

---

## Étape 3 — Config Service

### But
Centraliser la configuration de tous les services dans un seul endroit. Chaque service récupère sa config au démarrage.

### Dépendances
- `spring-cloud-config-server`
- `spring-cloud-starter-netflix-eureka-client`

### Classes à créer

```
config-service/src/main/java/com/conferencehub/config/
└── ConfigServiceApplication.java     ← @EnableConfigServer + @SpringBootApplication
```

### Configuration
```yaml
server:
  port: 8888
spring:
  application:
    name: config-service
  profiles:
    active: native                    # lit les configs depuis le classpath
  cloud:
    config:
      server:
        native:
          search-locations: classpath:/config-repo
eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka
```

### Dossier de configuration partagée
```
config-service/src/main/resources/config-repo/
└── application.yml     ← configuration commune à tous les services
```

### ✅ Test
1. Lancer **discovery-service** d'abord
2. Lancer **config-service**
3. Vérifier sur Eureka (`http://localhost:8761`) que config-service est inscrit
4. Tester : `http://localhost:8888/application/default` → doit retourner la config

---

## Étape 4 — API Gateway

### But
Point d'entrée unique pour tous les clients. Route les requêtes vers le bon service.

### Dépendances
- `spring-cloud-starter-gateway` (WebFlux, pas servlet !)
- `spring-cloud-starter-netflix-eureka-client`
- `spring-boot-starter-oauth2-resource-server`
- `springdoc-openapi-starter-webflux-ui` (attention : **webflux**, pas webmvc)

### Classes

```
api-gateway/src/main/java/com/conferencehub/gateway/
├── ApiGatewayApplication.java
└── config/
    └── SecurityConfig.java     ← @EnableWebFluxSecurity (pas @EnableWebSecurity !)
```

### Routage (application.yml)
```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: keynote-service
          uri: lb://keynote-service          # lb = load balanced via Eureka
          predicates:
            - Path=/api/keynotes/**
        - id: conference-service
          uri: lb://conference-service
          predicates:
            - Path=/api/conferences/**
        - id: notification-service
          uri: lb://notification-service
          predicates:
            - Path=/api/notifications/**
```

### ✅ Test
1. Lancer discovery + config + gateway
2. Vérifier sur Eureka que le gateway est inscrit
3. Les routes ne fonctionneront pas encore (les services métier n'existent pas) → c'est normal

### ⚠️ Erreurs fréquentes
- Utiliser `@EnableWebSecurity` au lieu de `@EnableWebFluxSecurity` → la Gateway utilise WebFlux !
- Utiliser `springdoc-openapi-starter-webmvc-ui` au lieu de `webflux-ui`

---

## Étape 5 — Keynote Service

### But
Premier service métier. Gérer les intervenants (CRUD complet). Publier un événement Kafka quand un keynote est créé.

### Dépendances
- `spring-boot-starter-web`, `spring-boot-starter-validation`, `spring-boot-starter-data-jpa`
- `spring-cloud-starter-netflix-eureka-client`
- `spring-boot-starter-oauth2-resource-server`
- `spring-kafka`
- `mapstruct`, `mysql-connector-j`, `h2` (dev), `springdoc-openapi-starter-webmvc-ui`

### Structure des packages recommandée

```
keynote-service/src/main/java/com/conferencehub/keynote/
├── KeynoteServiceApplication.java
├── config/
│   └── SecurityConfig.java
├── entity/
│   └── Keynote.java
├── dto/
│   ├── KeynoteRequestDTO.java
│   └── KeynoteResponseDTO.java
├── repository/
│   └── KeynoteRepository.java
├── mapper/
│   └── KeynoteMapper.java
├── service/
│   ├── KeynoteService.java              (interface)
│   └── impl/
│       └── KeynoteServiceImpl.java
├── controller/
│   └── KeynoteController.java
├── exception/
│   ├── KeynoteNotFoundException.java
│   ├── KeynoteLinkedToConferenceException.java
│   └── GlobalExceptionHandler.java
└── kafka/
    ├── KeynoteEvent.java
    └── KeynoteEventProducer.java
```

### Entité Keynote

```java
@Entity
@Table(name = "keynotes")
public class Keynote {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    private String nom;

    @NotBlank
    private String prenom;

    @NotBlank @Email @Column(unique = true)
    private String email;

    @NotBlank
    private String fonction;
}
```

### DTOs

```java
// KeynoteRequestDTO (pour création/modification)
public record KeynoteRequestDTO(
    @NotBlank String nom,
    @NotBlank String prenom,
    @NotBlank @Email String email,
    @NotBlank String fonction
) {}

// KeynoteResponseDTO (pour les réponses)
public record KeynoteResponseDTO(
    Long id, String nom, String prenom,
    String email, String fonction
) {}
```

### Repository
```java
public interface KeynoteRepository extends JpaRepository<Keynote, Long> {
    Page<Keynote> findByNomContainingOrPrenomContainingOrFonctionContaining(
        String nom, String prenom, String fonction, Pageable pageable);
    boolean existsByEmail(String email);
}
```

### Événement Kafka
```java
public record KeynoteEvent(String type, Long keynoteId, String nom,
                            String prenom, String email) {}
```

**Topic :** `keynote-events`
**Événement publié :** `KEYNOTE_CREATED`

### Endpoints

| Méthode | URL | Rôle | Accès |
|---------|-----|------|-------|
| `POST` | `/api/keynotes` | Créer un keynote | ADMIN, MANAGER |
| `PUT` | `/api/keynotes/{id}` | Modifier un keynote | ADMIN, MANAGER |
| `DELETE` | `/api/keynotes/{id}` | Supprimer (si non lié) | ADMIN |
| `GET` | `/api/keynotes` | Lister avec pagination | Tous |
| `GET` | `/api/keynotes/{id}` | Consulter par id | Tous |
| `GET` | `/api/keynotes/search?q=` | Rechercher | Tous |

### Règles métier
- L'email d'un keynote doit être **unique**
- Un keynote ne peut **pas être supprimé** s'il est lié à une conférence

### ✅ Test
1. Lancer discovery + config + gateway + keynote-service
2. Tester le CRUD via Swagger : `http://localhost:8081/swagger-ui.html`
3. Tester via le gateway : `http://localhost:8080/api/keynotes`
4. Vérifier sur Eureka que keynote-service est inscrit

> 📖 **Le guide d'implémentation détaillé continue dans le fichier [`GUIDE_IMPLEMENTATION.md`](./GUIDE_IMPLEMENTATION.md)**

---

*Voir [GUIDE_IMPLEMENTATION.md](./GUIDE_IMPLEMENTATION.md) pour les étapes 6 à 10 + sécurité + monitoring + Docker + roadmap + checklist.*

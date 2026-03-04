# 📘 GUIDE D'IMPLÉMENTATION — ConferenceHub (Suite)

> Ce fichier continue le guide commencé dans [README.md](./README.md).
> Il couvre les étapes 6 à 10, la sécurité, le monitoring, Docker et les conseils.

---

## Étape 6 — Conference Service ⭐ (Le Plus Complexe)

### But
Gérer les conférences. Appeler keynote-service via **OpenFeign** pour récupérer les détails des intervenants. Publier des événements sur **Kafka**.

### Dépendances clés
- Tout comme keynote-service PLUS :
- `spring-cloud-starter-openfeign` (appels inter-services)
- `spring-boot-starter-aop` (requis pour Resilience4J)
- `resilience4j-spring-boot3` (Circuit Breaker, Retry, TimeLimiter)
- `spring-kafka` (publication d'événements)

### Structure des packages

```
conference-service/src/main/java/com/conferencehub/conference/
├── ConferenceServiceApplication.java     ← @EnableFeignClients + @SpringBootApplication
├── config/
│   └── SecurityConfig.java
├── entity/
│   ├── Conference.java
│   └── ConferenceKeynote.java            ← table de jointure locale
├── enums/
│   ├── ConferenceType.java               ← ACADEMIQUE, COMMERCIALE
│   └── ConferenceStatut.java             ← PLANIFIEE, EN_COURS, TERMINEE, ANNULEE
├── dto/
│   ├── ConferenceRequestDTO.java
│   ├── ConferenceResponseDTO.java
│   └── KeynoteDTO.java                   ← DTO pour les données reçues via Feign
├── repository/
│   └── ConferenceRepository.java
├── mapper/
│   └── ConferenceMapper.java
├── service/
│   ├── ConferenceService.java
│   └── impl/
│       └── ConferenceServiceImpl.java
├── controller/
│   └── ConferenceController.java
├── feign/
│   ├── KeynoteFeignClient.java           ← interface Feign
│   └── KeynoteFeignFallback.java         ← fallback si keynote-service est indisponible
├── exception/
│   ├── ConferenceNotFoundException.java
│   └── GlobalExceptionHandler.java
└── kafka/
    ├── ConferenceEvent.java
    └── ConferenceEventProducer.java
```

### Entité Conference

```java
@Entity
@Table(name = "conferences")
public class Conference {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    private String titre;

    @Enumerated(EnumType.STRING)
    private ConferenceType type;             // ACADEMIQUE, COMMERCIALE

    @Enumerated(EnumType.STRING)
    private ConferenceStatut statut = ConferenceStatut.PLANIFIEE;

    @Future
    private LocalDate date;

    @Min(1)
    private Integer duree;

    @ElementCollection
    @CollectionTable(name = "conference_keynotes",
                     joinColumns = @JoinColumn(name = "conference_id"))
    @Column(name = "keynote_id")
    private List<Long> keynoteIds = new ArrayList<>();

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() { createdAt = updatedAt = LocalDateTime.now(); }

    @PreUpdate
    void onUpdate() { updatedAt = LocalDateTime.now(); }
}
```

### Enums

```java
public enum ConferenceType { ACADEMIQUE, COMMERCIALE }
public enum ConferenceStatut { PLANIFIEE, EN_COURS, TERMINEE, ANNULEE }
```

### Client Feign vers Keynote-Service

```java
@FeignClient(name = "keynote-service", fallback = KeynoteFeignFallback.class)
public interface KeynoteFeignClient {

    @GetMapping("/api/keynotes/{id}")
    KeynoteDTO getKeynoteById(@PathVariable Long id);

    @GetMapping("/api/keynotes")
    List<KeynoteDTO> getAllKeynotes();
}
```

### Fallback Resilience4J

```java
@Component
public class KeynoteFeignFallback implements KeynoteFeignClient {

    @Override
    public KeynoteDTO getKeynoteById(Long id) {
        // Retourner un DTO vide ou partiel
        return new KeynoteDTO(id, "Indisponible", "Indisponible", null, null);
    }

    @Override
    public List<KeynoteDTO> getAllKeynotes() {
        return Collections.emptyList();
    }
}
```

### Configuration Resilience4J (application.yml)

```yaml
resilience4j:
  circuitbreaker:
    instances:
      keynoteService:
        slidingWindowSize: 10
        failureRateThreshold: 50
        waitDurationInOpenState: 10s
        permittedNumberOfCallsInHalfOpenState: 3
  retry:
    instances:
      keynoteService:
        maxAttempts: 3
        waitDuration: 1s
  timelimiter:
    instances:
      keynoteService:
        timeoutDuration: 3s
```

### Événements Kafka publiés

| Événement | Topic | Quand |
|-----------|-------|-------|
| `CONFERENCE_CREATED` | `conference-events` | Création d'une conférence |
| `CONFERENCE_STATUS_CHANGED` | `conference-events` | Changement de statut |

### Endpoints

| Méthode | URL | Rôle | Accès |
|---------|-----|------|-------|
| `POST` | `/api/conferences` | Créer une conférence | ADMIN, MANAGER |
| `PUT` | `/api/conferences/{id}` | Modifier | ADMIN, MANAGER |
| `DELETE` | `/api/conferences/{id}` | Supprimer | ADMIN |
| `GET` | `/api/conferences` | Lister (pagination + filtres) | Tous |
| `GET` | `/api/conferences/{id}` | Consulter par id | Tous |
| `PATCH` | `/api/conferences/{id}/statut` | Changer le statut | ADMIN, MANAGER |
| `GET` | `/api/conferences/search?q=` | Rechercher | Tous |

### Règle métier importante
- Un keynote peut intervenir dans **plusieurs** conférences
- Une conférence peut avoir **plusieurs** keynotes

### ✅ Test
1. Lancer tous les services infrastructure + keynote-service + conference-service
2. Créer des keynotes d'abord
3. Créer une conférence en référençant des keynoteIds
4. Vérifier que les détails keynotes sont récupérés via Feign
5. **Tester le fallback** : arrêter keynote-service et refaire un GET → la conférence doit être retournée avec des données partielles

### ⚠️ Erreurs fréquentes
- Oublier `@EnableFeignClients` sur l'application principale
- Oublier `spring-boot-starter-aop` pour Resilience4J
- Ne pas activer le fallback dans la config Feign : `spring.cloud.openfeign.circuitbreaker.enabled=true`

---

## Étape 7 — Notification Service

### But
Consommer les événements Kafka et sauvegarder les notifications en base. Fournir une API REST pour consulter l'historique et retenter l'envoi.

### Structure des packages

```
notification-service/src/main/java/com/conferencehub/notification/
├── NotificationServiceApplication.java
├── config/
│   └── SecurityConfig.java
├── entity/
│   └── Notification.java
├── enums/
│   ├── TypeEvenement.java
│   └── NotificationStatut.java
├── dto/
│   └── NotificationResponseDTO.java
├── repository/
│   └── NotificationRepository.java
├── service/
│   ├── NotificationService.java
│   └── impl/
│       └── NotificationServiceImpl.java
├── controller/
│   └── NotificationController.java
├── kafka/
│   ├── KafkaConsumerConfig.java
│   ├── KeynoteEventConsumer.java
│   └── ConferenceEventConsumer.java
└── exception/
    └── GlobalExceptionHandler.java
```

### Entité Notification

```java
@Entity
@Table(name = "notifications")
public class Notification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank @Email
    private String destinataire;

    @NotBlank
    private String sujet;

    @NotBlank @Column(columnDefinition = "TEXT")
    private String contenu;

    @Enumerated(EnumType.STRING)
    private TypeEvenement typeEvenement;

    private Long referenceId;

    @Enumerated(EnumType.STRING)
    private NotificationStatut statut = NotificationStatut.EN_ATTENTE;

    private LocalDateTime dateEnvoi;
    private Integer tentatives = 0;
    private String erreurMessage;
}
```

### Enums

```java
public enum TypeEvenement {
    KEYNOTE_CREATED, CONFERENCE_CREATED, STATUS_CHANGED
}

public enum NotificationStatut {
    EN_ATTENTE, ENVOYEE, ECHOUEE
}
```

### Consommateur Kafka — Exemple

```java
@Component
public class ConferenceEventConsumer {

    private final NotificationService notificationService;

    @KafkaListener(topics = "conference-events", groupId = "notification-group")
    public void handleConferenceEvent(String message) {
        // 1. Désérialiser le message JSON
        // 2. Selon le type d'événement :
        //    - CONFERENCE_CREATED → notifier les managers
        //    - STATUS_CHANGED vers ANNULEE → notifier les concernés
        // 3. Sauvegarder la notification en base
        // 4. Tenter l'envoi (email, ou juste log en dev)
        // 5. Mettre à jour le statut (ENVOYEE ou ECHOUEE)
    }
}
```

### Tableau des événements consommés

| Événement | Action |
|-----------|--------|
| `KEYNOTE_CREATED` | Email de bienvenue au keynote |
| `CONFERENCE_CREATED` | Notifier les managers |
| `STATUS_CHANGED` → EN_COURS | Rappel aux concernés |
| `STATUS_CHANGED` → ANNULEE | Email d'annulation |

### Endpoints REST

| Méthode | URL | Rôle |
|---------|-----|------|
| `GET` | `/api/notifications` | Lister (pagination) |
| `GET` | `/api/notifications?email=` | Filtrer par destinataire |
| `GET` | `/api/notifications?statut=ECHOUEE` | Filtrer les échecs |
| `POST` | `/api/notifications/retry/{id}` | Retenter un envoi échoué |

### Règles
- Chaque notification est **persistée en base**
- En cas d'échec : `statut = ECHOUEE`, `tentatives++`, `erreurMessage` renseigné
- On peut **retenter** manuellement via POST `/retry/{id}`

### ✅ Test
1. Lancer la stack complète avec Kafka
2. Créer un keynote → vérifier qu'un événement est consommé
3. Créer une conférence → vérifier qu'un événement est consommé
4. GET `/api/notifications` → les notifications doivent apparaître

---

## Étape 8 — Sécurité Keycloak

### Principe

```
Client → (login Keycloak) → reçoit un JWT
Client → (requête + JWT) → API Gateway → valide JWT → route vers le service
Le service → valide aussi le JWT → vérifie le rôle → accepte ou refuse
```

### Configuration Keycloak

Le fichier `keycloak-service/realm-export.json` contient :
- **Realm** : `conferencehub`
- **Rôles** : `ROLE_ADMIN`, `ROLE_MANAGER`, `ROLE_USER`
- **Client** : `conferencehub-client` (public, OIDC)
- **Utilisateurs de test** : admin/admin, manager/manager, user/user

### Protection dans la Gateway (WebFlux)

```java
@EnableWebFluxSecurity
public class SecurityConfig {
    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http
            .csrf(csrf -> csrf.disable())
            .authorizeExchange(ex -> ex
                .pathMatchers("/actuator/**").permitAll()
                .pathMatchers("/v3/api-docs/**", "/swagger-ui/**").permitAll()
                .anyExchange().authenticated())
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
            .build();
    }
}
```

### Protection dans les micro-services (Servlet)

```java
@Configuration
@EnableMethodSecurity   // pour utiliser @PreAuthorize
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/**").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
            .build();
    }
}
```

### Sécurisation par rôle dans les Controller

```java
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@PostMapping
public ResponseEntity<KeynoteResponseDTO> createKeynote(@RequestBody KeynoteRequestDTO dto) { ... }

@PreAuthorize("hasRole('ADMIN')")
@DeleteMapping("/{id}")
public ResponseEntity<Void> deleteKeynote(@PathVariable Long id) { ... }
```

### Récupérer l'email depuis le JWT

```java
@GetMapping("/me")
public String getCurrentEmail(@AuthenticationPrincipal Jwt jwt) {
    return jwt.getClaimAsString("email");
}
```

### Matrice des accès

| Action | ADMIN | MANAGER | USER |
|--------|-------|---------|------|
| Créer keynote | ✅ | ✅ | ❌ |
| Modifier keynote | ✅ | ✅ | ❌ |
| Supprimer keynote | ✅ | ❌ | ❌ |
| Lister keynotes | ✅ | ✅ | ✅ |
| Créer conférence | ✅ | ✅ | ❌ |
| Modifier conférence | ✅ | ✅ | ❌ |
| Supprimer conférence | ✅ | ❌ | ❌ |
| Changer statut | ✅ | ✅ | ❌ |
| Voir notifications | ✅ | ✅ | ✅ |
| Retry notification | ✅ | ❌ | ❌ |

---

## Étape 9 — Monitoring

### Actuator (par service)
Déjà configuré dans chaque service. Config dans application.yml :

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info,prometheus
  tracing:
    sampling:
      probability: 1.0     # 100% des traces envoyées à Zipkin
```

### Prometheus
Le fichier `monitoring/prometheus.yml` scrape automatiquement les métriques de tous les services.

### Grafana
- URL : `http://localhost:3000` (admin/admin par défaut)
- La datasource Prometheus est auto-configurée via `monitoring/grafana/provisioning/`
- Dashboards à créer : JVM metrics, HTTP request rate, error rate

### Zipkin
- URL : `http://localhost:9411`
- Trace les appels inter-services (ex: Gateway → Conference → Keynote)
- Utile pour diagnostiquer les latences

### ✅ Test
1. Lancer la stack Docker complète
2. `http://localhost:8081/actuator/prometheus` → métriques brutes
3. `http://localhost:9090` (Prometheus) → `up` dans les targets
4. `http://localhost:3000` (Grafana) → créer un dashboard
5. `http://localhost:9411` (Zipkin) → voir les traces

---

## Étape 10 — Docker & Déploiement

### Dockerfile (même modèle pour chaque service)
Chaque service a un Dockerfile multi-stage :
1. **Build** : compile avec Maven
2. **Run** : image légère JRE uniquement

### docker-compose.yml — Ordre de démarrage

```
1. MySQL, Zookeeper           ← pas de dépendance
2. Kafka                       ← dépend de Zookeeper
3. Keycloak, Zipkin            ← indépendants
4. Prometheus, Grafana         ← indépendants
5. discovery-service           ← base de l'architecture
6. config-service              ← dépend de discovery
7. api-gateway                 ← dépend de discovery + config + keycloak
8. keynote-service             ← dépend de mysql + kafka + discovery + config
9. conference-service          ← dépend de mysql + kafka + discovery + config
10. notification-service       ← dépend de mysql + kafka + discovery + config
```

### Lancer tout

```bash
docker compose up --build -d
```

### Vérifier

```bash
docker compose ps          # tous les services doivent être "running"
docker compose logs -f     # voir les logs en temps réel
```

### Ports récapitulatifs

| Service | Port |
|---------|------|
| API Gateway | 8080 |
| Keynote Service | 8081 |
| Conference Service | 8082 |
| Notification Service | 8083 |
| Keycloak | 8084 |
| Discovery (Eureka) | 8761 |
| Config Service | 8888 |
| MySQL | 3306 |
| Kafka | 29092 |
| Prometheus | 9090 |
| Grafana | 3000 |
| Zipkin | 9411 |

---

## 🗺 Roadmap de Développement

### Phase 1 — MVP (Minimum Viable Product)
- ✅ Projet parent Maven
- ✅ Discovery + Config + Gateway
- ✅ Keynote-service (CRUD basique)
- ✅ Conference-service (CRUD + Feign basique)

### Phase 2 — Événements & Notifications
- Kafka : publication des événements
- Notification-service : consommation + persistance

### Phase 3 — Résilience
- Resilience4J sur l'appel Feign (Circuit Breaker, Retry, TimeLimiter)
- Fallback si keynote-service est indisponible

### Phase 4 — Sécurité
- Intégration Keycloak
- Protection Gateway + Resource Servers
- Gestion des rôles (ADMIN, MANAGER, USER)

### Phase 5 — Monitoring & Observabilité
- Actuator + Prometheus + Grafana
- Zipkin pour le tracing distribué

### Phase 6 — Déploiement Final
- Dockerfiles pour chaque service
- Docker Compose complet
- Tests d'intégration end-to-end

---

## ✅ Checklist de Progression

### Infrastructure
- [ ] Projet parent Maven compile (`mvn validate`)
- [ ] Discovery-service démarre sur le port 8761
- [ ] Config-service démarre et s'inscrit sur Eureka
- [ ] API Gateway démarre et les routes sont définies

### Keynote-Service
- [ ] Entité + DTO + Repository + Service + Controller créés
- [ ] CRUD fonctionne via Swagger (port 8081)
- [ ] CRUD fonctionne via Gateway (port 8080)
- [ ] Événement KEYNOTE_CREATED publié sur Kafka
- [ ] Email unique vérifié
- [ ] Suppression refusée si lié à une conférence

### Conference-Service
- [ ] Entité Conference + enums créés
- [ ] CRUD conférence fonctionne
- [ ] Table de jointure conference_keynotes fonctionne
- [ ] Appel Feign vers keynote-service fonctionne
- [ ] Fallback Resilience4J fonctionne (arrêter keynote-service)
- [ ] Événements CONFERENCE_CREATED et STATUS_CHANGED publiés
- [ ] Changement de statut fonctionne

### Notification-Service
- [ ] Entité Notification créée
- [ ] Consumer Kafka consomme les événements
- [ ] Notifications persistées en base
- [ ] API REST de consultation fonctionne
- [ ] Retry des notifications échouées fonctionne

### Sécurité
- [ ] Keycloak démarre avec le realm importé
- [ ] JWT généré via Keycloak
- [ ] Gateway valide le JWT
- [ ] Services métier valident le JWT
- [ ] Rôles ADMIN/MANAGER/USER appliqués

### Monitoring
- [ ] /actuator/prometheus accessible sur chaque service
- [ ] Prometheus scrape les métriques
- [ ] Grafana affiche un dashboard
- [ ] Zipkin trace les appels inter-services

### Déploiement
- [ ] Chaque service a un Dockerfile fonctionnel
- [ ] docker-compose up --build lance toute la stack
- [ ] Tous les services sont healthy

---

## 💡 Conseils Pédagogiques

### 1. Ne pas tout faire d'un coup
Implémentez **un service à la fois**. Ne passez au suivant que quand le précédent fonctionne.

### 2. Testez à chaque étape
Après chaque changement :
- Le service démarre-t-il sans erreur ?
- Les endpoints répondent-ils ?
- Le service apparaît-il sur Eureka ?

### 3. Profil dev = H2, profil docker = MySQL
En développement local, utilisez H2 (base en mémoire) pour aller vite.
MySQL sera utilisé uniquement dans Docker.

### 4. Comment ne pas se perdre
- Suivez les étapes dans l'ordre
- Cochez la checklist au fur et à mesure
- Un commit Git par étape majeure

### 5. Découpage du travail (si vous êtes seul)
| Jour | Objectif |
|------|----------|
| Jour 1 | Infrastructure : discovery + config + gateway |
| Jour 2 | Keynote-service complet (CRUD + Kafka) |
| Jour 3 | Conference-service (CRUD + Feign + Resilience4J) |
| Jour 4 | Notification-service (Kafka consumer + API) |
| Jour 5 | Sécurité Keycloak |
| Jour 6 | Monitoring + Docker Compose + tests finaux |

### 6. Les 5 erreurs les plus fréquentes

| # | Erreur | Solution |
|---|--------|----------|
| 1 | Le service ne s'inscrit pas sur Eureka | Vérifier `eureka.client.service-url.defaultZone` |
| 2 | Feign retourne 404 | Vérifier que le nom dans `@FeignClient` correspond au `spring.application.name` |
| 3 | Gateway ne route pas | Vérifier les predicates dans `spring.cloud.gateway.routes` |
| 4 | Kafka connection refused | Vérifier `bootstrap-servers` (localhost:29092 en dev, kafka:9092 en Docker) |
| 5 | JWT non validé | Vérifier `issuer-uri` dans la config OAuth2 |

### 7. Ordre de priorité si vous manquez de temps

```
OBLIGATOIRE :  discovery → config → gateway → keynote → conference
IMPORTANT :    notification → sécurité Keycloak
BONUS :        monitoring → Grafana dashboards → Zipkin
```

---

> 🎓 **Bon courage !** Suivez les étapes une par une, testez souvent, et n'hésitez pas à consulter la checklist pour savoir où vous en êtes.

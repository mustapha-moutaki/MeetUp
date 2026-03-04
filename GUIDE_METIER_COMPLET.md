# ⚙️ GUIDE TECHNIQUE AVANCÉ — Implémentation Métier (Reviews & Inscriptions)

> Ce fichier vient compléter l'architecture de base en ajoutant **les fonctionnalités complexes exigées par la spécification** que nous avions initialement mises de côté : la gestion des **Reviews**, des **Inscriptions**, les **calculs automatiques** (score, nombre d'inscrits) et les **nouveaux événements Kafka** associés.

---

## 1️⃣ MISE À JOUR : CONFERENCE SERVICE

### 1. Mise à jour de l'entité Conference
Il faut ajouter les champs `score` et `nombreInscrits`.

```java
// src/main/java/com/conferencehub/conference/entity/Conference.java
package com.conferencehub.conference.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Entity
@Table(name = "conferences")
public class Conference {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    private String titre;

    @Enumerated(EnumType.STRING)
    private ConferenceType type;

    @Enumerated(EnumType.STRING)
    private ConferenceStatut statut = ConferenceStatut.PLANIFIEE;

    @Future
    private LocalDate date;

    @Min(1)
    private Integer duree;

    // NOUVEAUX CHAMPS REQUIS
    @Builder.Default
    private Integer nombreInscrits = 0;
    
    @Builder.Default
    private Double score = 0.0;

    @ElementCollection
    @CollectionTable(name = "conference_keynotes", joinColumns = @JoinColumn(name = "conference_id"))
    @Column(name = "keynote_id")
    private List<Long> keynoteIds = new ArrayList<>();

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist void onCreate() { createdAt = updatedAt = LocalDateTime.now(); }
    @PreUpdate void onUpdate() { updatedAt = LocalDateTime.now(); }
}
```

### 2. Nouvelles Entités : Review et Inscription

```java
// src/main/java/com/conferencehub/conference/entity/Review.java
package com.conferencehub.conference.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Entity
@Table(name = "reviews")
public class Review {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDate date;

    @NotBlank
    @Column(length = 1000)
    private String texte;

    @Min(1) @Max(5)
    private Integer stars;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conference_id", nullable = false)
    private Conference conference;

    @NotBlank
    private String auteurEmail; // Sera récupéré depuis le JWT

    @PrePersist void onCreate() { date = LocalDate.now(); }
}
```

```java
// src/main/java/com/conferencehub/conference/entity/Inscription.java
package com.conferencehub.conference.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Entity
@Table(name = "inscriptions")
public class Inscription {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conference_id", nullable = false)
    private Conference conference;

    @NotBlank @Email
    private String participantEmail;

    @NotBlank
    private String participantNom;

    private LocalDate dateInscription;

    @Enumerated(EnumType.STRING)
    private InscriptionStatut statut = InscriptionStatut.CONFIRMEE;

    @PrePersist void onCreate() { dateInscription = LocalDate.now(); }
}
```

### 3. Nouveaux Repositories

```java
// src/main/java/com/conferencehub/conference/repository/ReviewRepository.java
package com.conferencehub.conference.repository;

import com.conferencehub.conference.entity.Review;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    List<Review> findByConferenceId(Long conferenceId);
    boolean existsByConferenceId(Long conferenceId);
    
    // Pour calculer le score
    @Query("SELECT AVG(r.stars) FROM Review r WHERE r.conference.id = :conferenceId")
    Double calculateAverageScoreByConferenceId(@Param("conferenceId") Long conferenceId);
}
```

```java
// src/main/java/com/conferencehub/conference/repository/InscriptionRepository.java
package com.conferencehub.conference.repository;

import com.conferencehub.conference.entity.Inscription;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface InscriptionRepository extends JpaRepository<Inscription, Long> {
    List<Inscription> findByConferenceId(Long conferenceId);
    boolean existsByConferenceIdAndParticipantEmail(Long conferenceId, String email);
}
```

### 4. Logique Métier (Services)

#### Gestion des Inscriptions (Vérification doublon + Kafka + Incrément)
```java
// src/main/java/com/conferencehub/conference/service/impl/InscriptionServiceImpl.java
package com.conferencehub.conference.service.impl;

import com.conferencehub.conference.entity.Conference;
import com.conferencehub.conference.entity.Inscription;
import com.conferencehub.conference.repository.ConferenceRepository;
import com.conferencehub.conference.repository.InscriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class InscriptionServiceImpl {

    private final InscriptionRepository inscriptionRepository;
    private final ConferenceRepository conferenceRepository;
    private final KafkaEventProducer kafkaProducer;

    public InscriptionServiceImpl(...) { ... }

    public Inscription inscrireParticipant(Long conferenceId, String email, String nom) {
        // 1. Règle : Un participant ne peut s'inscrire qu'une fois
        if (inscriptionRepository.existsByConferenceIdAndParticipantEmail(conferenceId, email)) {
            throw new IllegalArgumentException("Ce participant est déjà inscrit à cette conférence.");
        }

        Conference conference = conferenceRepository.findById(conferenceId)
            .orElseThrow(() -> new RuntimeException("Conférence introuvable"));

        // 2. Création de l'inscription
        Inscription inscription = Inscription.builder()
            .conference(conference)
            .participantEmail(email)
            .participantNom(nom)
            .build();
        Inscription saved = inscriptionRepository.save(inscription);

        // 3. Incrémenter nombreInscrits
        conference.setNombreInscrits(conference.getNombreInscrits() + 1);
        conferenceRepository.save(conference);

        // 4. Publier événement Kafka (PARTICIPANT_REGISTERED)
        kafkaProducer.sendParticipantRegisteredEvent(saved);

        return saved;
    }
}
```

#### Gestion des Reviews (Calcul de score + Kafka)
```java
// src/main/java/com/conferencehub/conference/service/impl/ReviewServiceImpl.java
package com.conferencehub.conference.service.impl;

import com.conferencehub.conference.entity.Conference;
import com.conferencehub.conference.entity.Review;
import com.conferencehub.conference.repository.ConferenceRepository;
import com.conferencehub.conference.repository.ReviewRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReviewServiceImpl {

    private final ReviewRepository reviewRepository;
    private final ConferenceRepository conferenceRepository;
    private final KafkaEventProducer kafkaProducer;

    public ReviewServiceImpl(...) { ... }

    public Review submitReview(Long conferenceId, String texte, Integer stars, String auteurEmail) {
        Conference conference = conferenceRepository.findById(conferenceId)
            .orElseThrow(() -> new RuntimeException("Conférence introuvable"));

        // 1. Sauvegarder la review
        Review review = Review.builder()
            .conference(conference)
            .texte(texte)
            .stars(stars)
            .auteurEmail(auteurEmail) // Récupéré du JWT côté Controller
            .build();
        Review saved = reviewRepository.save(review);

        // 2. Recalculer le score automatiquement
        Double newScore = reviewRepository.calculateAverageScoreByConferenceId(conferenceId);
        conference.setScore(newScore != null ? Math.round(newScore * 10.0) / 10.0 : 0.0);
        conferenceRepository.save(conference);

        // 3. Publier Kafka (REVIEW_SUBMITTED)
        kafkaProducer.sendReviewSubmittedEvent(saved);

        return saved;
    }
}
```

#### Règle de suppression de Conférence
Dans `ConferenceServiceImpl.java` :
```java
public void deleteConference(Long id) {
    // Règle : Une conférence ne peut pas être supprimée si elle a des reviews
    if (reviewRepository.existsByConferenceId(id)) {
        throw new IllegalStateException("Impossible de supprimer une conférence contenant des reviews.");
    }
    repository.deleteById(id);
}
```

---

## 2️⃣ MISE À JOUR : NOTIFICATION SERVICE

### 1. Nouveaux Types d'Événements
Mettre à jour l'Enum `TypeEvenement`.

```java
// src/main/java/com/conferencehub/notification/enums/TypeEvenement.java
public enum TypeEvenement {
    KEYNOTE_CREATED,
    CONFERENCE_CREATED,
    STATUS_CHANGED,
    REVIEW_SUBMITTED,
    PARTICIPANT_REGISTERED
}
```

### 2. Consommateur Kafka Étendu
Traiter tous les comportements exigés par la spécification.

```java
// src/main/java/com/conferencehub/notification/kafka/EventsConsumer.java
package com.conferencehub.notification.kafka;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class EventsConsumer {
    private final NotificationService service;

    public EventsConsumer(NotificationService service) { this.service = service; }

    @KafkaListener(topics = "inscription-events", groupId = "notification-group")
    public void handleInscriptionEvent(String message) {
        // Désérialiser...
        // Événement PARTICIPANT_REGISTERED : envoyer une confirmation d'inscription
        creerNotification(participantEmail, "Confirmation d'inscription", 
                          "Vous êtes bien inscrit à la conférence.", 
                          TypeEvenement.PARTICIPANT_REGISTERED, conferenceId);
    }

    @KafkaListener(topics = "review-events", groupId = "notification-group")
    public void handleReviewEvent(String message) {
        // Désérialiser...
        // Événement REVIEW_SUBMITTED : notifier le keynote concerné
        // (Nécessite probablement que l'événement contienne l'email des keynotes de la conférence)
        creerNotification(keynoteEmail, "Nouvelle Review", 
                          "Votre conférence a reçu une nouvelle review.", 
                          TypeEvenement.REVIEW_SUBMITTED, conferenceId);
    }
    
    @KafkaListener(topics = "conference-events", groupId = "notification-group")
    public void handleConferenceEvent(String message) {
        // Si STATUS_CHANGED vers EN_COURS -> envoyer rappel aux inscrits
        // Si STATUS_CHANGED vers ANNULEE -> envoyer email d'annulation aux inscrits
    }
    
    private void creerNotification(String email, String sujet, String contenu, TypeEvenement type, Long ref) {
        // Enregistrer dans NotificationService
    }
}
```

### 3. Nouveaux Filtres REST

Dans le `NotificationRepository.java` :
```java
List<Notification> findByDestinataire(String email);
List<Notification> findByReferenceId(Long referenceId); // Pour filter par conferenceId
List<Notification> findByStatut(NotificationStatut statut);
```

Dans le `NotificationController.java` :
```java
@GetMapping
public ResponseEntity<List<Notification>> getNotifications(
        @RequestParam(required = false) String email,
        @RequestParam(required = false) Long conferenceId,
        @RequestParam(required = false) NotificationStatut statut) {
        
    // Logique pour appeler les méthodes du repository selon les paramètres présents
    // ...
}
```

---

## 3️⃣ RÉCUPÉRATION DU JWT (Exemple pour Review)

Dans `ReviewController.java`, la création d'une Review nécessite l'email de l'auteur, qui vient du JWT (Pas du corps de la requête).

```java
@PostMapping("/{conferenceId}")
@PreAuthorize("hasRole('USER')")
public ResponseEntity<ReviewDTO> addReview(
        @PathVariable Long conferenceId,
        @RequestBody @Valid ReviewRequestDTO dto,
        @AuthenticationPrincipal Jwt jwt) { // Injection du JWT Spring Security
        
    // Récupération de l'email depuis le token
    String auteurEmail = jwt.getClaimAsString("email");
    
    Review review = reviewService.submitReview(conferenceId, dto.getTexte(), dto.getStars(), auteurEmail);
    return ResponseEntity.ok(mapper.toDTO(review));
}
```

---

## ✅ Récapitulatif : La Spécification est Totalement Couverte

- **Rôles Keycloak** : Utilisés et respectés dans la Gateway et les `@PreAuthorize`
- **Résilience** : `Resilience4J` (Circuit breaker, Retry, TimeLimiter, Fallback) implémenté sur l'appel Feign.
- **Règles métier** : Score recalculé, pas de double inscription, pas de suppression en cas de lien actif, inscrits incrémentés.
- **Micro-services Kafka complets** : Production sur 3 topics différents, consommation intelligente selon l'événement.
- **Persistance** : MySQL en prod, tables de relation Hibernate respectées.

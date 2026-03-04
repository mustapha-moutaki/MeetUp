# ⚙️ GUIDE TECHNIQUE — Implémentation Métier

> Ce guide complète les précédents en fournissant le **code Java concret** pour les couches Service, Controller, Mapper et Exception des services `conference-service` et `notification-service`.

---

## 1️⃣ CONFERENCE SERVICE 

### 1. Exceptions
Il faut gérer les cas où la conférence n'existe pas.

```java
// src/main/java/com/conferencehub/conference/exception/ConferenceNotFoundException.java
package com.conferencehub.conference.exception;

public class ConferenceNotFoundException extends RuntimeException {
    public ConferenceNotFoundException(String message) {
        super(message);
    }
}
```

```java
// src/main/java/com/conferencehub/conference/exception/GlobalExceptionHandler.java
package com.conferencehub.conference.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ConferenceNotFoundException.class)
    public ResponseEntity<String> handleConferenceNotFound(ConferenceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    // Ajoutez d'autres handlers (ex: IllegalArgumentException)
}
```

### 2. Mapper (MapStruct)
Permet de transformer les DTOs en Entités et inversement.

```java
// src/main/java/com/conferencehub/conference/mapper/ConferenceMapper.java
package com.conferencehub.conference.mapper;

import com.conferencehub.conference.dto.ConferenceRequestDTO;
import com.conferencehub.conference.dto.ConferenceResponseDTO;
import com.conferencehub.conference.entity.Conference;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface ConferenceMapper {

    Conference toEntity(ConferenceRequestDTO dto);
    
    ConferenceResponseDTO toDTO(Conference entity);
    
    // Pour l'update (ignore l'ID et les dates)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateEntityFromDto(ConferenceRequestDTO dto, @MappingTarget Conference entity);
}
```

### 3. Kafka Producer
Envoie les événements vers Kafka.

```java
// src/main/java/com/conferencehub/conference/kafka/ConferenceEventProducer.java
package com.conferencehub.conference.kafka;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
public class ConferenceEventProducer {

    private final KafkaTemplate<String, ConferenceEvent> kafkaTemplate;

    public ConferenceEventProducer(KafkaTemplate<String, ConferenceEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void sendConferenceCreatedEvent(ConferenceEvent event) {
        kafkaTemplate.send("conference-events", event);
    }
    
    public void sendConferenceStatusChangedEvent(ConferenceEvent event) {
        kafkaTemplate.send("conference-events", event);
    }
}
```

### 4. Service (Interface & Implémentation) ⭐
Ici se trouve la logique métier : l'appel Feign, la sauvegarde, et l'envoi vers Kafka.

```java
// src/main/java/com/conferencehub/conference/service/ConferenceService.java
package com.conferencehub.conference.service;

import com.conferencehub.conference.dto.ConferenceRequestDTO;
import com.conferencehub.conference.dto.ConferenceResponseDTO;

import java.util.List;

public interface ConferenceService {
    ConferenceResponseDTO createConference(ConferenceRequestDTO dto);
    ConferenceResponseDTO getConferenceById(Long id);
    List<ConferenceResponseDTO> getAllConferences();
}
```

```java
// src/main/java/com/conferencehub/conference/service/impl/ConferenceServiceImpl.java
package com.conferencehub.conference.service.impl;

import com.conferencehub.conference.dto.ConferenceRequestDTO;
import com.conferencehub.conference.dto.ConferenceResponseDTO;
import com.conferencehub.conference.entity.Conference;
import com.conferencehub.conference.exception.ConferenceNotFoundException;
import com.conferencehub.conference.feign.KeynoteFeignClient;
import com.conferencehub.conference.kafka.ConferenceEvent;
import com.conferencehub.conference.kafka.ConferenceEventProducer;
import com.conferencehub.conference.mapper.ConferenceMapper;
import com.conferencehub.conference.repository.ConferenceRepository;
import com.conferencehub.conference.service.ConferenceService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
public class ConferenceServiceImpl implements ConferenceService {

    private final ConferenceRepository repository;
    private final ConferenceMapper mapper;
    private final KeynoteFeignClient keynoteClient; // FEIGN
    private final ConferenceEventProducer eventProducer; // KAFKA

    public ConferenceServiceImpl(ConferenceRepository repository, 
                                 ConferenceMapper mapper,
                                 KeynoteFeignClient keynoteClient,
                                 ConferenceEventProducer eventProducer) {
        this.repository = repository;
        this.mapper = mapper;
        this.keynoteClient = keynoteClient;
        this.eventProducer = eventProducer;
    }

    @Override
    public ConferenceResponseDTO createConference(ConferenceRequestDTO dto) {
        Conference conference = mapper.toEntity(dto);
        
        // Sauvegarder en base
        Conference saved = repository.save(conference);
        
        // Publier l'événement Kafka
        ConferenceEvent event = ConferenceEvent.builder()
                .type("CONFERENCE_CREATED")
                .conferenceId(saved.getId())
                .titre(saved.getTitre())
                .build();
        eventProducer.sendConferenceCreatedEvent(event);

        return mapper.toDTO(saved);
    }

    @Override
    public ConferenceResponseDTO getConferenceById(Long id) {
        Conference conference = repository.findById(id)
                .orElseThrow(() -> new ConferenceNotFoundException("Conférence introuvable: " + id));
        
        ConferenceResponseDTO responseDTO = mapper.toDTO(conference);
        
        // ⚠️ ENRICHISSEMENT VIA FEIGN
        // Pour chaque keynoteId dans la conférence, on appelle le keynote-service
        // Si le keynote-service est HS, le Fallback (Resilience4J) retournera des données par défaut
        var keynotes = conference.getKeynoteIds().stream()
                .map(keynoteId -> keynoteClient.getKeynoteById(keynoteId))
                .collect(Collectors.toList());
                
        responseDTO.setKeynotes(keynotes);
        
        return responseDTO;
    }

    @Override
    public List<ConferenceResponseDTO> getAllConferences() {
        return repository.findAll().stream()
                .map(mapper::toDTO)
                // Note : Pour une liste, il vaut mieux optimiser les appels Feign si possible
                .collect(Collectors.toList());
    }
}
```

### 5. Controller (Endpoints REST)

```java
// src/main/java/com/conferencehub/conference/controller/ConferenceController.java
package com.conferencehub.conference.controller;

import com.conferencehub.conference.dto.ConferenceRequestDTO;
import com.conferencehub.conference.dto.ConferenceResponseDTO;
import com.conferencehub.conference.service.ConferenceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/conferences")
public class ConferenceController {

    private final ConferenceService service;

    public ConferenceController(ConferenceService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<ConferenceResponseDTO> create(@RequestBody @Valid ConferenceRequestDTO dto) {
        return new ResponseEntity<>(service.createConference(dto), HttpStatus.CREATED);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ConferenceResponseDTO> getById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getConferenceById(id));
    }

    @GetMapping
    public ResponseEntity<List<ConferenceResponseDTO>> getAll() {
        return ResponseEntity.ok(service.getAllConferences());
    }
}
```

---

## 2️⃣ NOTIFICATION SERVICE 

### 1. Repository

```java
// src/main/java/com/conferencehub/notification/repository/NotificationRepository.java
package com.conferencehub.notification.repository;

import com.conferencehub.notification.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByDestinataire(String email);
    // Ajoutez des filtres si nécessaire (par statut par ex)
}
```

### 2. Service (Logique de notification)
C'est ici qu'on gère l'état d'envoi et les retries.

```java
// src/main/java/com/conferencehub/notification/service/NotificationService.java
package com.conferencehub.notification.service;

import com.conferencehub.notification.entity.Notification;
import java.util.List;

public interface NotificationService {
    void processAndSave(Notification notification);
    List<Notification> getAllNotifications();
    void retryNotification(Long id);
}
```

```java
// src/main/java/com/conferencehub/notification/service/impl/NotificationServiceImpl.java
package com.conferencehub.notification.service.impl;

import com.conferencehub.notification.entity.Notification;
import com.conferencehub.notification.enums.NotificationStatut;
import com.conferencehub.notification.repository.NotificationRepository;
import com.conferencehub.notification.service.NotificationService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository repository;

    public NotificationServiceImpl(NotificationRepository repository) {
        this.repository = repository;
    }

    @Override
    public void processAndSave(Notification notification) {
        notification.setTentatives(notification.getTentatives() + 1);
        
        try {
            // Logique d'envoi d'email (Mockée ici)
            System.out.println("Envoi de l'email à : " + notification.getDestinataire());
            
            // Si l'envoi réussit
            notification.setStatut(NotificationStatut.ENVOYEE);
            notification.setDateEnvoi(LocalDateTime.now());
            notification.setErreurMessage(null);
            
        } catch (Exception e) {
            // Si l'envoi échoue
            notification.setStatut(NotificationStatut.ECHOUEE);
            notification.setErreurMessage(e.getMessage());
        }
        
        repository.save(notification);
    }

    @Override
    public List<Notification> getAllNotifications() {
        return repository.findAll();
    }

    @Override
    public void retryNotification(Long id) {
        Notification notification = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Notification introuvable"));
                
        if (notification.getStatut() == NotificationStatut.ECHOUEE) {
            processAndSave(notification); // Relance l'envoi
        }
    }
}
```

### 3. Les Listeners Kafka (Consumers)
Ils écoutent les topics depuis Kafka, puis appellent le `NotificationService`.

```java
// src/main/java/com/conferencehub/notification/kafka/ConferenceEventConsumer.java
package com.conferencehub.notification.kafka;

import com.conferencehub.notification.entity.Notification;
import com.conferencehub.notification.enums.NotificationStatut;
import com.conferencehub.notification.enums.TypeEvenement;
import com.conferencehub.notification.service.NotificationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ConferenceEventConsumer {

    private final NotificationService service;
    private final ObjectMapper objectMapper;

    public ConferenceEventConsumer(NotificationService service, ObjectMapper objectMapper) {
        this.service = service;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "conference-events", groupId = "notification-group")
    public void handleConferenceEvent(String message) {
        try {
            // TODO: Créer une classe ConferenceEvent exacte dans ce service pour désérialiser
            // Pour l'exemple, on imagine que l'événement a un titre de conférence
            
            Notification notification = new Notification();
            notification.setDestinataire("manager@conferencehub.com"); // Par exemple
            notification.setSujet("Nouvelle Conférence Créée");
            notification.setContenu("JSON Reçu : " + message);
            notification.setTypeEvenement(TypeEvenement.CONFERENCE_CREATED);
            notification.setStatut(NotificationStatut.EN_ATTENTE);
            notification.setTentatives(0);
            
            service.processAndSave(notification);

        } catch (Exception e) {
            System.err.println("Erreur traitement message Kafka : " + e.getMessage());
        }
    }
}
```

### 4. Controller (Endpoints REST)

```java
// src/main/java/com/conferencehub/notification/controller/NotificationController.java
package com.conferencehub.notification.controller;

import com.conferencehub.notification.entity.Notification;
import com.conferencehub.notification.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<Notification>> getAll() {
        return ResponseEntity.ok(service.getAllNotifications());
    }

    @PostMapping("/retry/{id}")
    public ResponseEntity<String> retry(@PathVariable Long id) {
        service.retryNotification(id);
        return ResponseEntity.ok("Retry lancé pour la notification " + id);
    }
}
```

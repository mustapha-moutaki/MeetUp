package com.conferencehub.conference.entity;

import com.conferencehub.conference.enums.InscriptionStatut;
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
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conference_id", nullable = false)
    private Conference conference;

    @NotBlank
    @Email
    private String participantEmail;

    @NotBlank
    private String participantNom;

    private LocalDate dateInscription;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private InscriptionStatut statut = InscriptionStatut.CONFIRMEE;

    @PrePersist
    void onCreate() {
        dateInscription = LocalDate.now();
    }
}

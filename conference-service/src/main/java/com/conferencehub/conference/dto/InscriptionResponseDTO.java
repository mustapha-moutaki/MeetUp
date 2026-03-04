package com.conferencehub.conference.dto;

import com.conferencehub.conference.enums.InscriptionStatut;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class InscriptionResponseDTO {
    private Long id;
    private String participantEmail;
    private String participantNom;
    private LocalDate dateInscription;
    private InscriptionStatut statut;
}

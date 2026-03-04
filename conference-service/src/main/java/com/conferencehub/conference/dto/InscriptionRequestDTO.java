package com.conferencehub.conference.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class InscriptionRequestDTO {
    @NotBlank
    @Email
    private String participantEmail;
    @NotBlank
    private String participantNom;
}

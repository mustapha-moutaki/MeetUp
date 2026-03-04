package com.conferencehub.conference.service;

import com.conferencehub.conference.dto.InscriptionRequestDTO;
import com.conferencehub.conference.dto.InscriptionResponseDTO;

import java.util.List;

public interface InscriptionService {
    InscriptionResponseDTO inscrireParticipant(Long conferenceId, InscriptionRequestDTO dto);

    List<InscriptionResponseDTO> getInscriptionsByConference(Long conferenceId);
}

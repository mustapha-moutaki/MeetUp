package com.conferencehub.conference.service.impl;

import com.conferencehub.conference.dto.InscriptionRequestDTO;
import com.conferencehub.conference.dto.InscriptionResponseDTO;
import com.conferencehub.conference.entity.Conference;
import com.conferencehub.conference.entity.Inscription;
import com.conferencehub.conference.exception.ConferenceNotFoundException;
import com.conferencehub.conference.kafka.KafkaEventProducer;
import com.conferencehub.conference.mapper.InscriptionMapper;
import com.conferencehub.conference.repository.ConferenceRepository;
import com.conferencehub.conference.repository.InscriptionRepository;
import com.conferencehub.conference.service.InscriptionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class InscriptionServiceImpl implements InscriptionService {

    private final InscriptionRepository inscriptionRepository;
    private final ConferenceRepository conferenceRepository;
    private final InscriptionMapper mapper;
    private final KafkaEventProducer kafkaProducer;

    public InscriptionServiceImpl(InscriptionRepository inscriptionRepository,
            ConferenceRepository conferenceRepository,
            InscriptionMapper mapper,
            KafkaEventProducer kafkaProducer) {
        this.inscriptionRepository = inscriptionRepository;
        this.conferenceRepository = conferenceRepository;
        this.mapper = mapper;
        this.kafkaProducer = kafkaProducer;
    }

    @Override
    public InscriptionResponseDTO inscrireParticipant(Long conferenceId, InscriptionRequestDTO dto) {
        if (inscriptionRepository.existsByConferenceIdAndParticipantEmail(conferenceId, dto.getParticipantEmail())) {
            throw new IllegalArgumentException("Ce participant est déjà inscrit à cette conférence.");
        }

        Conference conference = conferenceRepository.findById(conferenceId)
                .orElseThrow(() -> new ConferenceNotFoundException("Conférence introuvable"));

        Inscription inscription = Inscription.builder()
                .conference(conference)
                .participantEmail(dto.getParticipantEmail())
                .participantNom(dto.getParticipantNom())
                .build();
        Inscription saved = inscriptionRepository.save(inscription);

        conference.setNombreInscrits(conference.getNombreInscrits() + 1);
        conferenceRepository.save(conference);

        kafkaProducer.sendParticipantRegisteredEvent(saved);

        return mapper.toDTO(saved);
    }

    @Override
    public List<InscriptionResponseDTO> getInscriptionsByConference(Long conferenceId) {
        return mapper.toDTOList(inscriptionRepository.findByConferenceId(conferenceId));
    }
}

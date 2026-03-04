package com.conferencehub.conference.repository;

import com.conferencehub.conference.entity.Inscription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InscriptionRepository extends JpaRepository<Inscription, Long> {
    List<Inscription> findByConferenceId(Long conferenceId);

    boolean existsByConferenceIdAndParticipantEmail(Long conferenceId, String email);
}

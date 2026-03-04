package com.conferencehub.conference.kafka;

import com.conferencehub.conference.entity.Conference;
import com.conferencehub.conference.entity.Inscription;
import com.conferencehub.conference.entity.Review;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
public class KafkaEventProducer {

    private final KafkaTemplate<String, ConferenceEvent> kafkaTemplate;

    public KafkaEventProducer(KafkaTemplate<String, ConferenceEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void sendConferenceCreatedEvent(Conference conference) {
        ConferenceEvent event = ConferenceEvent.builder()
                .type("CONFERENCE_CREATED")
                .conferenceId(conference.getId())
                .titre(conference.getTitre())
                .build();
        kafkaTemplate.send("conference-events", event);
    }

    public void sendConferenceStatusChangedEvent(Conference conference) {
        ConferenceEvent event = ConferenceEvent.builder()
                .type("STATUS_CHANGED")
                .conferenceId(conference.getId())
                .titre(conference.getTitre())
                .payloadDetails(conference.getStatut().name())
                .build();
        kafkaTemplate.send("conference-events", event);
    }

    public void sendReviewSubmittedEvent(Review review) {
        ConferenceEvent event = ConferenceEvent.builder()
                .type("REVIEW_SUBMITTED")
                .conferenceId(review.getConference().getId())
                .titre(review.getConference().getTitre())
                .payloadDetails("Review from: " + review.getAuteurEmail() + " Stars: " + review.getStars())
                .build();
        kafkaTemplate.send("review-events", event);
    }

    public void sendParticipantRegisteredEvent(Inscription inscription) {
        ConferenceEvent event = ConferenceEvent.builder()
                .type("PARTICIPANT_REGISTERED")
                .conferenceId(inscription.getConference().getId())
                .titre(inscription.getConference().getTitre())
                .payloadDetails(inscription.getParticipantEmail())
                .build();
        kafkaTemplate.send("inscription-events", event);
    }
}

package com.conferencehub.conference.service.impl;

import com.conferencehub.conference.dto.ReviewRequestDTO;
import com.conferencehub.conference.dto.ReviewResponseDTO;
import com.conferencehub.conference.entity.Conference;
import com.conferencehub.conference.entity.Review;
import com.conferencehub.conference.exception.ConferenceNotFoundException;
import com.conferencehub.conference.kafka.KafkaEventProducer;
import com.conferencehub.conference.mapper.ReviewMapper;
import com.conferencehub.conference.repository.ConferenceRepository;
import com.conferencehub.conference.repository.ReviewRepository;
import com.conferencehub.conference.service.ReviewService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class ReviewServiceImpl implements ReviewService {

    private final ReviewRepository reviewRepository;
    private final ConferenceRepository conferenceRepository;
    private final ReviewMapper mapper;
    private final KafkaEventProducer kafkaProducer;

    public ReviewServiceImpl(ReviewRepository reviewRepository,
            ConferenceRepository conferenceRepository,
            ReviewMapper mapper,
            KafkaEventProducer kafkaProducer) {
        this.reviewRepository = reviewRepository;
        this.conferenceRepository = conferenceRepository;
        this.mapper = mapper;
        this.kafkaProducer = kafkaProducer;
    }

    @Override
    public ReviewResponseDTO submitReview(Long conferenceId, ReviewRequestDTO dto, String auteurEmail) {
        Conference conference = conferenceRepository.findById(conferenceId)
                .orElseThrow(() -> new ConferenceNotFoundException("Conference introuvable"));

        Review review = Review.builder()
                .conference(conference)
                .texte(dto.getTexte())
                .stars(dto.getStars())
                .auteurEmail(auteurEmail)
                .build();
        Review saved = reviewRepository.save(review);

        Double newScore = reviewRepository.calculateAverageScoreByConferenceId(conferenceId);
        conference.setScore(newScore != null ? Math.round(newScore * 10.0) / 10.0 : 0.0);
        conferenceRepository.save(conference);

        kafkaProducer.sendReviewSubmittedEvent(saved);

        return mapper.toDTO(saved);
    }

    @Override
    public List<ReviewResponseDTO> getReviewsByConference(Long conferenceId) {
        return mapper.toDTOList(reviewRepository.findByConferenceId(conferenceId));
    }
}

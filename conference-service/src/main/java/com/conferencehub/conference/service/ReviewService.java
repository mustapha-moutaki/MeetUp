package com.conferencehub.conference.service;

import com.conferencehub.conference.dto.ReviewRequestDTO;
import com.conferencehub.conference.dto.ReviewResponseDTO;

import java.util.List;

public interface ReviewService {
    ReviewResponseDTO submitReview(Long conferenceId, ReviewRequestDTO dto, String auteurEmail);

    List<ReviewResponseDTO> getReviewsByConference(Long conferenceId);
}

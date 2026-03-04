package com.conferencehub.conference.controller;

import com.conferencehub.conference.dto.ReviewRequestDTO;
import com.conferencehub.conference.dto.ReviewResponseDTO;
import com.conferencehub.conference.service.ReviewService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/conferences/{conferenceId}/reviews")
public class ReviewController {

    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<ReviewResponseDTO> addReview(
            @PathVariable Long conferenceId,
            @RequestBody @Valid ReviewRequestDTO dto,
            @AuthenticationPrincipal Jwt jwt) {

        String auteurEmail = jwt.getClaimAsString("email");
        return new ResponseEntity<>(service.submitReview(conferenceId, dto, auteurEmail), HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<ReviewResponseDTO>> getReviews(@PathVariable Long conferenceId) {
        return ResponseEntity.ok(service.getReviewsByConference(conferenceId));
    }
}

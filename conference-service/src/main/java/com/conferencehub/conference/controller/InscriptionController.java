package com.conferencehub.conference.controller;

import com.conferencehub.conference.dto.InscriptionRequestDTO;
import com.conferencehub.conference.dto.InscriptionResponseDTO;
import com.conferencehub.conference.service.InscriptionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/conferences/{conferenceId}/inscriptions")
public class InscriptionController {

    private final InscriptionService service;

    public InscriptionController(InscriptionService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<InscriptionResponseDTO> inscrire(
            @PathVariable Long conferenceId,
            @RequestBody @Valid InscriptionRequestDTO dto) {
        return new ResponseEntity<>(service.inscrireParticipant(conferenceId, dto), HttpStatus.CREATED);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<List<InscriptionResponseDTO>> getInscriptions(@PathVariable Long conferenceId) {
        return ResponseEntity.ok(service.getInscriptionsByConference(conferenceId));
    }
}

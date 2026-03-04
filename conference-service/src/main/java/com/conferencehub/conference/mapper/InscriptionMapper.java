package com.conferencehub.conference.mapper;

import com.conferencehub.conference.dto.InscriptionResponseDTO;
import com.conferencehub.conference.entity.Inscription;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(componentModel = "spring")
public interface InscriptionMapper {
    InscriptionResponseDTO toDTO(Inscription entity);

    List<InscriptionResponseDTO> toDTOList(List<Inscription> entities);
}

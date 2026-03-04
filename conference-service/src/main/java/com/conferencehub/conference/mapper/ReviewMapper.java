package com.conferencehub.conference.mapper;

import com.conferencehub.conference.dto.ReviewResponseDTO;
import com.conferencehub.conference.entity.Review;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(componentModel = "spring")
public interface ReviewMapper {
    ReviewResponseDTO toDTO(Review entity);

    List<ReviewResponseDTO> toDTOList(List<Review> entities);
}

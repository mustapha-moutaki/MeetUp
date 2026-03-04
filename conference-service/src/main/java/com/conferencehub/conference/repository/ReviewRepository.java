package com.conferencehub.conference.repository;

import com.conferencehub.conference.entity.Review;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    List<Review> findByConferenceId(Long conferenceId);

    boolean existsByConferenceId(Long conferenceId);

    @Query("SELECT AVG(r.stars) FROM Review r WHERE r.conference.id = :conferenceId")
    Double calculateAverageScoreByConferenceId(@Param("conferenceId") Long conferenceId);
}

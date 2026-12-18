package de.ct.manager.schedule.event;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ClubEventMotionRepository extends JpaRepository<ClubEventMotion, String> {

    List<ClubEventMotion> findByEventIdOrderByPositionAscIdAsc(String eventId);

    @Query("SELECT m FROM ClubEventMotion m WHERE m.id = :id AND m.event.id = :eventId")
    Optional<ClubEventMotion> findInEvent(String id, String eventId);
}

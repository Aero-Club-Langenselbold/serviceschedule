package de.ct.manager.schedule.event;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClubEventAttendeeRepository extends JpaRepository<ClubEventAttendee, String> {

    @EntityGraph(attributePaths = { "participant", "addedBy" })
    List<ClubEventAttendee> findByEventIdOrderByNameAscIdAsc(String eventId);

    Optional<ClubEventAttendee> findByEventIdAndParticipantId(String eventId, String participantId);

    Optional<ClubEventAttendee> findByIdAndEventId(String id, String eventId);

    int countByEventIdAndLeftAtIsNull(String eventId);
}

package de.ct.manager.schedule.event;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClubEventRegistrationRepository extends JpaRepository<ClubEventRegistration, String> {

    @EntityGraph(attributePaths = "participant")
    List<ClubEventRegistration> findByEventId(String eventId);

    /** Of one member, for the list of the events. */
    List<ClubEventRegistration> findByParticipantId(String participantId);

    Optional<ClubEventRegistration> findByEventIdAndParticipantId(String eventId, String participantId);

    Optional<ClubEventRegistration> findByIdAndEventId(String id, String eventId);
}

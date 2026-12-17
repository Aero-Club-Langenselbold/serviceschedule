package de.ct.manager.schedule.event;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

/** Locks are taken in the order event, poll. Voting only locks the poll. */
public interface ClubEventPollRepository extends JpaRepository<ClubEventPoll, String> {

    List<ClubEventPoll> findByEventIdOrderByPositionAscIdAsc(String eventId);

    boolean existsByEventIdAndStatusIn(String eventId, Collection<ClubEventPoll.Status> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ClubEventPoll p WHERE p.id = :id AND p.event.id = :eventId")
    Optional<ClubEventPoll> findForUpdate(String id, String eventId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ClubEventPoll p WHERE p.event.id = :eventId AND p.status = 'OPEN' ORDER BY p.id")
    List<ClubEventPoll> findOpenForUpdate(String eventId);

    record Due(String eventId, String pollId) {
    }

    @Query("SELECT new de.ct.manager.schedule.event.ClubEventPollRepository$Due(p.event.id, p.id) FROM ClubEventPoll p WHERE p.status = 'OPEN' AND p.closesAt <= :now")
    List<Due> findDue(Instant now);
}

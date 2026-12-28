package de.ct.manager.schedule.event;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface ClubEventRepository extends JpaRepository<ClubEvent, String> {

    @EntityGraph(attributePaths = "type")
    List<ClubEvent> findAllByOrderByStartsAtAscNameAsc();

    /** The activities somebody organizes. */
    @Query("SELECT e FROM ClubEvent e JOIN e.organizers o WHERE o.id = :userId")
    List<ClubEvent> findByOrganizer(String userId);

    /** Only the id, so that the event is read for the first time when it is locked. */
    @Query("SELECT e.id FROM ClubEvent e WHERE e.joinCode = :code")
    Optional<String> findIdByJoinCode(String code);

    /** Locked until the end of the transaction: attendance changes one after another and never while the event ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM ClubEvent e WHERE e.id = :id")
    Optional<ClubEvent> findForUpdate(String id);
}

package de.ct.manager.schedule.event;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ClubEventTypeRepository extends JpaRepository<ClubEventType, String> {

    List<ClubEventType> findAllByOrderByPositionAscNameAsc();

    /** Before the type is deleted; the database would do the same. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE ClubEvent e SET e.type = null WHERE e.type = :type")
    void unlinkEvents(ClubEventType type);
}

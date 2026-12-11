package de.ct.manager.schedule.request;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import de.ct.manager.schedule.participant.Participant;


public interface RequestRepository extends JpaRepository<Request, String> {

    /** The requests of the member with this e-mail address (the owner, ignoring case). */
    List<Request> findAllByAuthor_EmailIgnoreCase(String email, Sort sort);

    Page<Request> findAllByAuthor_EmailIgnoreCase(String email, Pageable pageable);

    /** Keeps the requests of a participant that is removed: their name is stored, the link dropped. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Request r SET r.authorName = :name, r.author = null WHERE r.author = :participant")
    int detachAuthor(@Param("participant") Participant participant, @Param("name") String name);
}

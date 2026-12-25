package de.ct.manager.schedule.participant;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ParticipantRepository extends JpaRepository<Participant, String> {

    Optional<Participant> findByEmail(String email);

    /** Sets the range of services per plan of every member with the service; returns how many. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ParticipantServiceEntity ps SET ps.minAssignments = :min, ps.maxAssignments = :max WHERE ps.service.id = :serviceId")
    int updateServiceRange(@Param("serviceId") String serviceId, @Param("min") int min, @Param("max") Integer max);

    List<Participant> findAllByEmailIn(Collection<String> emails);

    /** The e-mail addresses (lower case) of the members holding one of the services; never call it with an empty list. */
    @Query("SELECT DISTINCT LOWER(ps.participant.email) FROM ParticipantServiceEntity ps WHERE ps.service.id IN :serviceIds AND ps.participant.email IS NOT NULL")
    List<String> findEmailsWithServices(@Param("serviceIds") Collection<String> serviceIds);

    /** The participant linked to a user; the e-mail address is compared ignoring case. */
    Optional<Participant> findFirstByEmailIgnoreCase(String email);

    /** The members on the plans (at least one service) by name, with their services in one query. */
    @EntityGraph(attributePaths = {"participantServices", "participantServices.service"})
    @Query("SELECT DISTINCT p FROM Participant p WHERE EXISTS (SELECT 1 FROM ParticipantServiceEntity ps WHERE ps.participant = p) "
            + "ORDER BY p.lastname, p.firstname")
    List<Participant> findAllOnSchedule();

    /**
     * The member list: search in names, e-mail and service names (empty = all; never null: PostgreSQL types a null parameter as bytea), without the members whose status is one of
     * {@code hiddenStatuses} (spelled as stored; only used when {@code hideStatuses}, since an empty IN list is not portable)
     * and, with {@code hideNoStatus}, without the members that have no status.
     */
    @Query("SELECT p FROM Participant p WHERE "
            + "(:search = '' OR "
            + "LOWER(p.firstname) LIKE LOWER(CONCAT('%', :search, '%')) OR "
            + "LOWER(p.lastname) LIKE LOWER(CONCAT('%', :search, '%')) OR "
            + "LOWER(p.email) LIKE LOWER(CONCAT('%', :search, '%')) OR "
            + "p in (SELECT ps.participant FROM ParticipantServiceEntity ps WHERE ps.service in (SELECT s FROM Service s WHERE LOWER(s.servicename) LIKE LOWER(CONCAT('%', :search, '%'))))) "
            + "AND (:hideStatuses = false OR p.memberStatus IS NULL OR p.memberStatus NOT IN :hiddenStatuses) "
            + "AND (:hideNoStatus = false OR (p.memberStatus IS NOT NULL AND TRIM(p.memberStatus) <> ''))")
    Page<Participant> findMembers(Pageable pageable, @Param("search") String search, @Param("hideStatuses") boolean hideStatuses,
            @Param("hiddenStatuses") Collection<String> hiddenStatuses, @Param("hideNoStatus") boolean hideNoStatus);
}

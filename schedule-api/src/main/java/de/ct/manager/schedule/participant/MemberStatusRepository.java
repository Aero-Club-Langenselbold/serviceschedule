package de.ct.manager.schedule.participant;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MemberStatusRepository extends JpaRepository<MemberStatus, String> {

    List<MemberStatus> findAllByOrderByPositionAscNameAsc();

    /** The statuses members have (spelled as stored), with the number of members of each. */
    @Query("SELECT p.memberStatus, COUNT(p) FROM Participant p WHERE p.memberStatus IS NOT NULL GROUP BY p.memberStatus")
    List<Object[]> countMembersByStatus();
}

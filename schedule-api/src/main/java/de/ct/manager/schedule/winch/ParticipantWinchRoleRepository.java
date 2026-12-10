package de.ct.manager.schedule.winch;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ParticipantWinchRoleRepository extends JpaRepository<ParticipantWinchRole, String> {

    @EntityGraph(attributePaths = "participant")
    List<ParticipantWinchRole> findAllByRole(WinchRole role);

    @EntityGraph(attributePaths = { "participant", "totalsSetBy" })
    List<ParticipantWinchRole> findAll();

    Optional<ParticipantWinchRole> findByParticipantIdAndRole(String participantId, WinchRole role);

    boolean existsByParticipantIdAndRole(String participantId, WinchRole role);
}

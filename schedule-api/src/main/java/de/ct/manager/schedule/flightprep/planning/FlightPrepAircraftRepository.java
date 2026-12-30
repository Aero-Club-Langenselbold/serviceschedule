package de.ct.manager.schedule.flightprep.planning;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FlightPrepAircraftRepository extends JpaRepository<FlightPrepAircraft, String> {

    @EntityGraph(attributePaths = "aircraft")
    List<FlightPrepAircraft> findAllBy();

    Optional<FlightPrepAircraft> findByAircraftId(String aircraftId);

    Optional<FlightPrepAircraft> findFirstByRegistrationIgnoreCase(String registration);
}

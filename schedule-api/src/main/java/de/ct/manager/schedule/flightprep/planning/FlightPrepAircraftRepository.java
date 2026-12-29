package de.ct.manager.schedule.flightprep.planning;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FlightPrepAircraftRepository extends JpaRepository<FlightPrepAircraft, String> {

    List<FlightPrepAircraft> findAllByOrderByTypeAscRegistrationAsc();

    Optional<FlightPrepAircraft> findFirstByRegistrationIgnoreCase(String registration);
}

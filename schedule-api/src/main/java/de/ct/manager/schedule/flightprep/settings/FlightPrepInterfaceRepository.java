package de.ct.manager.schedule.flightprep.settings;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FlightPrepInterfaceRepository extends JpaRepository<FlightPrepInterface, String> {

    Optional<FlightPrepInterface> findByKind(InterfaceKind kind);
}

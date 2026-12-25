package de.ct.manager.schedule.maintenance;

import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.AircraftSchema;
import de.ct.manager.schedule.user.UserDetailsImpl;
import lombok.extern.slf4j.Slf4j;

/**
 * The schemas of the aircraft, on which defects are marked. Every member sees them (with the aircraft), aircraft administrators
 * (maintenance or operations, checked by the controller) set and delete them. Only aircraft of the category {@code AIRCRAFT} have one.
 * Changing or deleting a schema leaves the locations of the defects as they are.
 */
@Service
@Slf4j
public class AircraftSchemaService {

    private final MaintenanceAircraftRepository aircraftRepository;
    private final MaintenanceAircraftSchemaRepository schemas;

    public AircraftSchemaService(MaintenanceAircraftRepository aircraftRepository, MaintenanceAircraftSchemaRepository schemas) {
        this.aircraftRepository = aircraftRepository;
        this.schemas = schemas;
    }

    /** Per aircraft id; aircraft without schema are missing. */
    @Transactional(readOnly = true)
    public Map<String, AircraftSchema> all() {
        return schemas.findAllBy().stream().collect(Collectors.toMap(schema -> schema.getAircraft().getId(), AircraftSchema::of));
    }

    /** The schema of the aircraft, null without. */
    @Transactional(readOnly = true)
    public AircraftSchema of(MaintenanceAircraft aircraft) {
        return schemas.findByAircraftId(aircraft.getId()).map(AircraftSchema::of).orElse(null);
    }

    @Transactional
    public void save(String aircraftId, AircraftSchema request, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = aircraftRepository.findById(aircraftId).orElseThrow(() -> MaintenanceAccess.notFound("Aircraft"));
        if (aircraft.getCategory() != EquipmentCategory.AIRCRAFT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only aircraft have a schema");
        }
        MaintenanceAircraftSchema schema = schemas.findByAircraftId(aircraftId).orElseGet(() -> {
            MaintenanceAircraftSchema created = new MaintenanceAircraftSchema();
            created.setAircraft(aircraft);
            return created;
        });
        schema.setEngine(request.engine());
        schema.setTail(request.tail());
        schema.setWingPosition(request.wingPosition());
        schema.setWingSpan(request.wingSpan());
        schema.setSeats(request.seats());
        schema.setLandingGear(request.landingGear());
        schema.setWinglets(request.winglets());
        schema.setFlaps(request.flaps());
        schema.setAirbrakes(request.airbrakes());
        schema.setWingStruts(request.wingStruts());
        schemas.save(schema);
        log.info("User {} set the schema of {}", currentUser.getUsername(), aircraft.getRegistration());
    }

    @Transactional
    public void delete(String aircraftId, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = aircraftRepository.findById(aircraftId).orElseThrow(() -> MaintenanceAccess.notFound("Aircraft"));
        deleteOf(aircraft);
        log.info("User {} deleted the schema of {}", currentUser.getUsername(), aircraft.getRegistration());
    }

    /** Removes the schema of the aircraft, if any (also when it is no longer of the category AIRCRAFT). */
    public void deleteOf(MaintenanceAircraft aircraft) {
        schemas.findByAircraftId(aircraft.getId()).ifPresent(schema -> {
            schemas.delete(schema);
            schemas.flush();
        });
    }

    /** A new location of a defect has to be a part of the schema of its aircraft, {@code 400} otherwise (also without schema). */
    public void requireLocation(MaintenanceAircraft aircraft, DefectLocation location) {
        MaintenanceAircraftSchema schema = schemas.findByAircraftId(aircraft.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "The aircraft has no schema"));
        if (!schema.zones().contains(location.zone())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The aircraft has no such part");
        }
    }
}

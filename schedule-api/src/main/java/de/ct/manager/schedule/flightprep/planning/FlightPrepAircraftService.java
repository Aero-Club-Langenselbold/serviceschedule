package de.ct.manager.schedule.flightprep.planning;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.flightprep.planning.RouteDtos.AircraftRequest;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.AircraftResponse;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.Deviation;
import tools.jackson.databind.json.JsonMapper;

/** The aircraft of the club with their performance and deviation table. */
@Service
public class FlightPrepAircraftService {

    private final FlightPrepAircraftRepository aircraft;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public FlightPrepAircraftService(FlightPrepAircraftRepository aircraft) {
        this.aircraft = aircraft;
    }

    @Transactional(readOnly = true)
    public List<AircraftResponse> list() {
        return aircraft.findAllByOrderByTypeAscRegistrationAsc().stream().map(this::response).toList();
    }

    @Transactional
    public List<AircraftResponse> create(AircraftRequest request) {
        return save(new FlightPrepAircraft(), request);
    }

    @Transactional
    public List<AircraftResponse> update(String id, AircraftRequest request) {
        FlightPrepAircraft existing = find(id);
        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(FlightPrepAircraft.class, id);
        }
        return save(existing, request);
    }

    /** Routes keep the values they were planned with. */
    @Transactional
    public List<AircraftResponse> delete(String id) {
        aircraft.delete(find(id));
        aircraft.flush();
        return list();
    }

    private FlightPrepAircraft find(String id) {
        return aircraft.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aircraft not found"));
    }

    /** The same registration (ignoring case) {@code 409}, the same heading (0 = 360) twice in the table {@code 400}. */
    private List<AircraftResponse> save(FlightPrepAircraft target, AircraftRequest request) {
        String registration = request.registration().strip();
        if (aircraft.findFirstByRegistrationIgnoreCase(registration).filter(other -> !other.getId().equals(target.getId())).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "There is an aircraft with this registration");
        }
        List<Deviation> deviations = request.deviations().stream().map(entry -> new Deviation(entry.heading() % 360, entry.deviation())).sorted(Comparator.comparing(Deviation::heading)).toList();
        if (deviations.stream().map(Deviation::heading).distinct().count() < deviations.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Every heading only once");
        }
        target.setType(request.type().strip());
        target.setRegistration(registration);
        target.setGlideRatio(request.glideRatio());
        target.setGlideSpeed(request.glideSpeed());
        target.setMinSink(request.minSink());
        target.setMinSinkSpeed(request.minSinkSpeed());
        target.setClimb(request.climb());
        target.setClimbSpeed(request.climbSpeed());
        target.setCruiseSpeed(request.cruiseSpeed());
        target.setDeviations(mapper.writeValueAsString(deviations));
        aircraft.saveAndFlush(target);
        return list();
    }

    private AircraftResponse response(FlightPrepAircraft item) {
        return new AircraftResponse(item.getId(), item.getVersion(), item.getType(), item.getRegistration(), item.getGlideRatio(), item.getGlideSpeed(), item.getMinSink(), item.getMinSinkSpeed(),
                item.getClimb(), item.getClimbSpeed(), item.getCruiseSpeed(), Arrays.asList(mapper.readValue(item.getDeviations(), Deviation[].class)));
    }
}

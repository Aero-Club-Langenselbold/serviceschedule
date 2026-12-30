package de.ct.manager.schedule.flightprep.planning;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.flightprep.planning.RouteDtos.AircraftRequest;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.AircraftResponse;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.AircraftValues;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.Ballast;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.ClubAircraftRequest;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.Deviation;
import de.ct.manager.schedule.maintenance.EquipmentCategory;
import de.ct.manager.schedule.maintenance.MaintenanceAircraft;
import de.ct.manager.schedule.maintenance.MaintenanceAircraftRepository;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.ModuleAccess;
import tools.jackson.databind.json.JsonMapper;

/**
 * The aircraft of the course calculation with their performance and deviation table: the ones of the club (category
 * {@code AIRCRAFT}), as they are in the list of the equipment, and further ones.
 */
@Service
public class FlightPrepAircraftService {

    /** The modules with the list of the equipment. */
    private static final Set<ClubModule> EQUIPMENT = Set.of(ClubModule.MAINTENANCE, ClubModule.DEFECTS, ClubModule.CHECKLISTS, ClubModule.WINCH);

    private final FlightPrepAircraftRepository aircraft;
    private final MaintenanceAircraftRepository equipment;
    private final ModuleAccess modules;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public FlightPrepAircraftService(FlightPrepAircraftRepository aircraft, MaintenanceAircraftRepository equipment, ModuleAccess modules) {
        this.aircraft = aircraft;
        this.equipment = equipment;
        this.modules = modules;
    }

    /** Aircraft of the club nothing is known about yet are only listed while the club keeps a list of its equipment. */
    @Transactional(readOnly = true)
    public List<AircraftResponse> list() {
        List<FlightPrepAircraft> known = aircraft.findAllBy();
        Set<String> withValues = known.stream().map(FlightPrepAircraft::getAircraft).filter(Objects::nonNull).map(MaintenanceAircraft::getId).collect(Collectors.toSet());
        Stream<FlightPrepAircraft> unknown = Collections.disjoint(modules.active(), EQUIPMENT) ? Stream.empty()
                : equipment.findAllByOrderByCategoryAscTypeAscRegistrationAsc().stream().filter(item -> isAircraft(item) && !withValues.contains(item.getId())).map(item -> {
                    FlightPrepAircraft empty = new FlightPrepAircraft();
                    empty.setAircraft(item);
                    return empty;
                });
        return Stream.concat(known.stream().filter(item -> item.getAircraft() == null || isAircraft(item.getAircraft())), unknown).map(this::response)
                .sorted(Comparator.comparing(AircraftResponse::type, String.CASE_INSENSITIVE_ORDER).thenComparing(AircraftResponse::registration, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private static boolean isAircraft(MaintenanceAircraft item) {
        return item.getCategory() == EquipmentCategory.AIRCRAFT;
    }

    /** What is known about an aircraft of the club; {@code 404} for other equipment. */
    @Transactional
    public List<AircraftResponse> saveOfClub(String aircraftId, ClubAircraftRequest request) {
        FlightPrepAircraft target = aircraft.findByAircraftId(aircraftId).orElse(null);
        if (!Objects.equals(target == null ? null : target.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(FlightPrepAircraft.class, aircraftId);
        }
        if (target == null) {
            target = new FlightPrepAircraft();
            target.setAircraft(equipment.findById(aircraftId).filter(FlightPrepAircraftService::isAircraft)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aircraft not found")));
        }
        return save(target, request);
    }

    @Transactional
    public List<AircraftResponse> create(AircraftRequest request) {
        return saveNamed(new FlightPrepAircraft(), request);
    }

    @Transactional
    public List<AircraftResponse> update(String id, AircraftRequest request) {
        FlightPrepAircraft existing = find(id);
        if (existing.getAircraft() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Its name belongs to the aircraft of the club");
        }
        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(FlightPrepAircraft.class, id);
        }
        return saveNamed(existing, request);
    }

    /** Routes keep the values they were planned with; the aircraft of the club itself stays. */
    @Transactional
    public List<AircraftResponse> delete(String id) {
        aircraft.delete(find(id));
        aircraft.flush();
        return list();
    }

    private FlightPrepAircraft find(String id) {
        return aircraft.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aircraft not found"));
    }

    /** The same registration as another one (ignoring case), also of the club, is {@code 409}. */
    private List<AircraftResponse> saveNamed(FlightPrepAircraft target, AircraftRequest request) {
        String registration = request.registration().strip();
        if (aircraft.findFirstByRegistrationIgnoreCase(registration).filter(other -> !other.getId().equals(target.getId())).isPresent()
                || !registration.equalsIgnoreCase(target.getRegistration()) && equipment.existsByRegistrationIgnoreCase(registration)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "There is an aircraft with this registration");
        }
        target.setType(request.type().strip());
        target.setRegistration(registration);
        return save(target, request);
    }

    /** The same heading (0 = 360) twice in the table is {@code 400}. */
    private List<AircraftResponse> save(FlightPrepAircraft target, AircraftValues request) {
        List<Deviation> deviations = request.deviations().stream().map(entry -> new Deviation(entry.heading() % 360, entry.deviation())).sorted(Comparator.comparing(Deviation::heading)).toList();
        if (deviations.stream().map(Deviation::heading).distinct().count() < deviations.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Every heading only once");
        }
        target.setGlideRatio(request.glideRatio());
        target.setGlideSpeed(request.glideSpeed());
        target.setMinSink(request.minSink());
        target.setMinSinkSpeed(request.minSinkSpeed());
        target.setClimb(request.climb());
        target.setClimbSpeed(request.climbSpeed());
        target.setCruiseSpeed(request.cruiseSpeed());
        target.setDeviations(mapper.writeValueAsString(deviations));
        target.setBallast(request.ballast() == null ? null : mapper.writeValueAsString(request.ballast()));
        aircraft.saveAndFlush(target);
        return list();
    }

    private AircraftResponse response(FlightPrepAircraft item) {
        MaintenanceAircraft club = item.getAircraft();
        // an entity has its id from its constructor on
        boolean known = item.getVersion() != null;
        return new AircraftResponse(known ? item.getId() : null, club == null ? null : club.getId(), item.getVersion(), club == null ? item.getType() : club.getType(),
                club == null ? item.getRegistration() : club.getRegistration(), item.getGlideRatio(), item.getGlideSpeed(), item.getMinSink(), item.getMinSinkSpeed(), item.getClimb(), item.getClimbSpeed(),
                item.getCruiseSpeed(), Arrays.asList(mapper.readValue(item.getDeviations(), Deviation[].class)), item.getBallast() == null ? null : mapper.readValue(item.getBallast(), Ballast.class));
    }
}

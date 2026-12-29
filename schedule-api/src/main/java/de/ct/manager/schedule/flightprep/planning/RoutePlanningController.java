package de.ct.manager.schedule.flightprep.planning;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.flightprep.aviation.RouteAirspaces;
import de.ct.manager.schedule.flightprep.aviation.RouteAirspaces.AirspaceCheck;
import de.ct.manager.schedule.flightprep.aviation.RouteAirspaces.CheckRequest;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.AircraftRequest;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.AircraftResponse;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.RouteDetail;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.RouteRequest;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.RouteSummary;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings;
import de.ct.manager.schedule.security.OwnSession;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** Routes of the members, the airspaces along them and the aircraft of the club. */
@RestController
@RequestMapping("/flight-preparation")
@RequiresModule(ClubModule.FLIGHT_PREPARATION)
@PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_FLIGHT_PREPARATION_MANAGE')")
public class RoutePlanningController {

    private static final String MANAGE = "hasAuthority('PERMISSION_FLIGHT_PREPARATION_MANAGE')";

    private final FlightRouteService routes;
    private final FlightPrepAircraftService aircraft;
    private final RouteAirspaces airspaces;
    private final InterfaceSettings settings;
    private final OwnSession ownSession;

    public RoutePlanningController(FlightRouteService routes, FlightPrepAircraftService aircraft, RouteAirspaces airspaces, InterfaceSettings settings, OwnSession ownSession) {
        this.routes = routes;
        this.aircraft = aircraft;
        this.airspaces = airspaces;
        this.settings = settings;
        this.ownSession = ownSession;
    }

    // --- routes: working as another user or as the club only the shared ones are there

    @GetMapping("/routes")
    public List<RouteSummary> routes(@AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        return routes.list(currentUser, ownSession.is(http));
    }

    @GetMapping("/routes/{id}")
    public RouteDetail route(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        return routes.get(id, currentUser, ownSession.is(http));
    }

    @PostMapping("/routes")
    public RouteDetail createRoute(@Valid @RequestBody RouteRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        ownSession.require(http);
        return routes.create(request, currentUser);
    }

    @PutMapping("/routes/{id}")
    public RouteDetail updateRoute(@PathVariable String id, @Valid @RequestBody RouteRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        ownSession.require(http);
        return routes.update(id, request, currentUser);
    }

    @DeleteMapping("/routes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRoute(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        routes.delete(id, currentUser, ownSession.is(http));
    }

    /** The airspaces along a route, which is neither stored nor logged. */
    @PostMapping("/airspace-check")
    public AirspaceCheck checkAirspaces(@Valid @RequestBody CheckRequest request) {
        return airspaces.check(request, settings.get(InterfaceKind.OPENAIP));
    }

    // --- aircraft

    @GetMapping("/aircraft")
    public List<AircraftResponse> aircraft() {
        return aircraft.list();
    }

    @PostMapping("/aircraft")
    @PreAuthorize(MANAGE)
    public List<AircraftResponse> createAircraft(@Valid @RequestBody AircraftRequest request) {
        return aircraft.create(request);
    }

    @PutMapping("/aircraft/{id}")
    @PreAuthorize(MANAGE)
    public List<AircraftResponse> updateAircraft(@PathVariable String id, @Valid @RequestBody AircraftRequest request) {
        return aircraft.update(id, request);
    }

    @DeleteMapping("/aircraft/{id}")
    @PreAuthorize(MANAGE)
    public List<AircraftResponse> deleteAircraft(@PathVariable String id) {
        return aircraft.delete(id);
    }
}

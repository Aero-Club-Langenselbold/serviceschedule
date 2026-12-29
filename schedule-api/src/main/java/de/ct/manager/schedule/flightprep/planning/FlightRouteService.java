package de.ct.manager.schedule.flightprep.planning;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.flightprep.planning.RouteDtos.RouteContent;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.RouteDetail;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.RouteRequest;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.RouteSummary;
import de.ct.manager.schedule.flightprep.planning.RouteDtos.Waypoint;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserPermission;
import tools.jackson.databind.json.JsonMapper;

/**
 * The routes of the members. A route nobody shared behaves for everybody else like an unknown one, also for administrators
 * and for whoever works as its member ({@code own = false}).
 */
@Service
public class FlightRouteService {

    static final int MAX_ROUTES = 200;

    private final FlightRouteRepository routes;
    private final MaintenanceAccess access;
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final Clock clock = Clock.systemUTC();

    public FlightRouteService(FlightRouteRepository routes, MaintenanceAccess access) {
        this.routes = routes;
        this.access = access;
    }

    /** {@code own}: the session is the one of the member. */
    @Transactional(readOnly = true)
    public List<RouteSummary> list(UserDetailsImpl user, boolean own) {
        List<FlightRoute> visible = routes.findVisible(own ? user.getId() : "");
        MaintenanceAccess.Names names = access.names(visible.stream().map(FlightRoute::getUser).toList());
        return visible.stream().map(route -> summary(route, content(route), user, own, names)).toList();
    }

    @Transactional(readOnly = true)
    public RouteDetail get(String id, UserDetailsImpl user, boolean own) {
        return detail(visible(id, user, own), user, own);
    }

    @Transactional
    public RouteDetail create(RouteRequest request, UserDetailsImpl user) {
        User owner = access.currentUser(user);
        if (routes.countByUser(owner) >= MAX_ROUTES) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Too many routes");
        }
        FlightRoute route = new FlightRoute();
        route.setUser(owner);
        return save(route, request, user);
    }

    /** Only the member changes a route; for others a shared one is {@code 403}. */
    @Transactional
    public RouteDetail update(String id, RouteRequest request, UserDetailsImpl user) {
        FlightRoute route = visible(id, user, true);
        if (!isOwner(route, user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the member changes a route");
        }
        if (!Objects.equals(route.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(FlightRoute.class, id);
        }
        return save(route, request, user);
    }

    private RouteDetail save(FlightRoute route, RouteRequest request, UserDetailsImpl user) {
        route.setName(request.name().strip());
        route.setShared(request.shared());
        route.setUpdatedAt(Instant.now(clock));
        route.setContent(mapper.writeValueAsString(request.content()));
        return detail(routes.saveAndFlush(route), user, true);
    }

    /** Administrators of the flight preparation tidy up what is shared, also of members who left. */
    @Transactional
    public void delete(String id, UserDetailsImpl user, boolean own) {
        FlightRoute route = visible(id, user, own);
        if (!deletable(route, user, own)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the member deletes a route");
        }
        routes.delete(route);
    }

    /** The membership ends: private routes go, shared ones stay with the club. */
    @Transactional
    public void forget(User user) {
        routes.deletePrivateOf(user);
    }

    private FlightRoute visible(String id, UserDetailsImpl user, boolean own) {
        return routes.findById(id).filter(route -> route.isShared() || own && isOwner(route, user))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Route not found"));
    }

    private static boolean isOwner(FlightRoute route, UserDetailsImpl user) {
        return MaintenanceAccess.isSameUser(route.getUser(), user);
    }

    private boolean deletable(FlightRoute route, UserDetailsImpl user, boolean own) {
        return own && isOwner(route, user) || route.isShared() && access.holds(user, UserPermission.PERMISSION_FLIGHT_PREPARATION_MANAGE);
    }

    private RouteContent content(FlightRoute route) {
        return mapper.readValue(route.getContent(), RouteContent.class);
    }

    private RouteDetail detail(FlightRoute route, UserDetailsImpl user, boolean own) {
        RouteContent content = content(route);
        return new RouteDetail(summary(route, content, user, own, access.names(List.of(route.getUser()))), route.getVersion(), content);
    }

    private RouteSummary summary(FlightRoute route, RouteContent content, UserDetailsImpl user, boolean own, MaintenanceAccess.Names names) {
        boolean mine = own && isOwner(route, user);
        return new RouteSummary(route.getId(), route.getName(), route.isShared(), mine, deletable(route, user, own), mine ? null : names.of(route.getUser()).name(), route.getUpdatedAt(),
                content.points().stream().map(Waypoint::name).toList());
    }
}

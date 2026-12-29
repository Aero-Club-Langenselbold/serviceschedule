package de.ct.manager.schedule.flightprep;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.flightprep.aviation.AirspaceGroup;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.AirfieldProperties;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.AirspaceProperties;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.AviationInfo;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.FeatureCollection;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.MapInfo;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.Place;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.ReportingPointProperties;
import de.ct.manager.schedule.flightprep.aviation.AviationImport;
import de.ct.manager.schedule.flightprep.aviation.AviationStore;
import de.ct.manager.schedule.flightprep.settings.FlightPrepInterface;
import de.ct.manager.schedule.flightprep.settings.InterfaceCheck;
import de.ct.manager.schedule.flightprep.settings.InterfaceDtos.CheckResult;
import de.ct.manager.schedule.flightprep.settings.InterfaceDtos.InterfaceRequest;
import de.ct.manager.schedule.flightprep.settings.InterfaceDtos.Interfaces;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;

/**
 * The flight preparation: every member reads the map, "Flugvorbereitungsadmins" keep its interfaces. Keys are write only,
 * no endpoint returns them.
 */
@RestController
@RequestMapping("/flight-preparation")
@RequiresModule(ClubModule.FLIGHT_PREPARATION)
@PreAuthorize("hasAuthority('PERMISSION_FLIGHT_PREPARATION_MANAGE')")
@Slf4j
public class FlightPreparationController {

    /** The import runs every night, so older data means that it has failed for days. */
    private static final Duration OUTDATED_AFTER = Duration.ofDays(7);
    private static final int MIN_SEARCH = 2;

    private final InterfaceSettings settings;
    private final InterfaceCheck check;
    private final AviationStore store;
    private final AviationImport aviationImport;

    public FlightPreparationController(InterfaceSettings settings, InterfaceCheck check, AviationStore store, AviationImport aviationImport) {
        this.settings = settings;
        this.check = check;
        this.store = store;
        this.aviationImport = aviationImport;
    }

    @GetMapping("/map")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_FLIGHT_PREPARATION_MANAGE')")
    public MapInfo map() {
        FlightPrepInterface openAip = settings.get(InterfaceKind.OPENAIP);
        Instant loadedAt = openAip.getDataLoadedAt();
        return new MapInfo(address(InterfaceKind.BASE_MAP), address(InterfaceKind.TERRAIN), address(InterfaceKind.AIP_LINK),
                new AviationInfo(openAip.isEnabled(), loadedAt, loadedAt != null && loadedAt.isBefore(Instant.now().minus(OUTDATED_AFTER))));
    }

    private String address(InterfaceKind kind) {
        FlightPrepInterface setting = settings.get(kind);
        return setting.isEnabled() ? setting.effectiveAddress() : null;
    }

    /** {@code bbox}: west,south,east,north in degrees, without it everything. {@code below}: metres above sea level the airspace begins at or below. */
    @GetMapping("/airspaces")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_FLIGHT_PREPARATION_MANAGE')")
    public FeatureCollection<AirspaceProperties> airspaces(@RequestParam(required = false) String bbox, @RequestParam(required = false) Integer below,
            @RequestParam(required = false, defaultValue = "") List<AirspaceGroup> groups) {
        return layer(bbox, section -> store.airspaces(section, groups, below));
    }

    @GetMapping("/airfields")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_FLIGHT_PREPARATION_MANAGE')")
    public FeatureCollection<AirfieldProperties> airfields(@RequestParam(required = false) String bbox) {
        return layer(bbox, store::airfields);
    }

    @GetMapping("/reporting-points")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_FLIGHT_PREPARATION_MANAGE')")
    public FeatureCollection<ReportingPointProperties> reportingPoints(@RequestParam(required = false) String bbox) {
        return layer(bbox, store::reportingPoints);
    }

    @GetMapping("/search")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_FLIGHT_PREPARATION_MANAGE')")
    public List<Place> search(@RequestParam(required = false, defaultValue = "") String query) {
        return query.strip().length() < MIN_SEARCH || !settings.get(InterfaceKind.OPENAIP).isEnabled() ? List.of() : store.search(query);
    }

    /** Nothing while openAIP is switched off, the stored data stays for later. */
    private <T> FeatureCollection<T> layer(String bbox, Function<Box, FeatureCollection<T>> features) {
        Box section = section(bbox);
        return settings.get(InterfaceKind.OPENAIP).isEnabled() ? features.apply(section) : new FeatureCollection<>("FeatureCollection", List.of(), false);
    }

    private static final Pattern NUMBER = Pattern.compile("-?\\d{1,3}(\\.\\d{1,20})?");

    private static Box section(String bbox) {
        if (bbox == null) {
            return Box.AREA;
        }
        String[] parts = bbox.split(",", -1);
        if (parts.length == 4 && List.of(parts).stream().allMatch(part -> NUMBER.matcher(part).matches())) {
            Box box = new Box(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
            if (box.west() <= box.east() && box.south() <= box.north()) {
                return box;
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "bbox: west,south,east,north");
    }

    // --- settings

    @GetMapping("/settings")
    public Interfaces settings() {
        return settings.list(kind -> kind == InterfaceKind.OPENAIP && aviationImport.isRunning());
    }

    /** A new key or address of openAIP loads its data at once, nobody should have to wait for the night. */
    @PutMapping("/settings/{kind}")
    public Interfaces save(@PathVariable InterfaceKind kind, @Valid @RequestBody InterfaceRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        settings.save(kind, request);
        log.info("Interface {} of the flight preparation changed by {}", kind, currentUser.getUsername());
        if (kind == InterfaceKind.OPENAIP && settings.get(kind).getLastSuccessAt() == null) {
            aviationImport.start();
        }
        return settings();
    }

    /** Back to the default address. */
    @DeleteMapping("/settings/{kind}")
    public Interfaces reset(@PathVariable InterfaceKind kind, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        settings.reset(kind);
        log.info("Interface {} of the flight preparation reset by {}", kind, currentUser.getUsername());
        return settings();
    }

    @DeleteMapping("/settings/{kind}/key")
    public Interfaces removeKey(@PathVariable InterfaceKind kind, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        settings.removeKey(kind);
        log.info("Key of the interface {} of the flight preparation removed by {}", kind, currentUser.getUsername());
        return settings();
    }

    @PostMapping("/settings/{kind}/check")
    public CheckResult check(@PathVariable InterfaceKind kind) {
        return check.check(kind);
    }

    /** Loads the aviation data now; {@code 409} without key, switched off or while it is running. */
    @PostMapping("/settings/aviation-data")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Interfaces load() {
        if (!aviationImport.start()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Without connection or running already");
        }
        return settings();
    }
}

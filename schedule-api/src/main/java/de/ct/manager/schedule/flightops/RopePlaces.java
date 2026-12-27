package de.ct.manager.schedule.flightops;

import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.operations.OperationsSettingsService;

/**
 * Where the ropes of the winch lie now: in the operating direction of today (the one of the winch driver, else the one
 * of the flight director, {@link FlightOpsService#ropeDirectionIdToday()}) while the positions follow the direction, else the fixed positions (see the operations settings). Rope id → position, e.g. "links".
 */
@Component
public class RopePositionsNow {

    private final FlightOpsService flightOps;
    private final OperationsSettingsService settings;

    public RopePositionsNow(FlightOpsService flightOps, OperationsSettingsService settings) {
        this.flightOps = flightOps;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public Map<String, String> byRope() {
        Map<String, String> positions = new HashMap<>();
        settings.ropePlaces(flightOps.ropeDirectionIdToday()).stream().filter(place -> place.position() != null)
                .forEach(place -> positions.put(place.ropeId(), place.position()));
        return positions;
    }
}

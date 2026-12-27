package de.ct.manager.schedule.flightops;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.operations.OperationsSettingsDtos.RopePlace;
import de.ct.manager.schedule.operations.OperationsSettingsService;
import de.ct.manager.schedule.util.ClubClock;
import de.ct.manager.schedule.winch.WinchRope;

/**
 * Where the ropes of the winch lie and what they are called on a day. The position of a rope is fixed, so its launches
 * and incidents always belong to it; while the names follow the operating direction, the direction of the day (the one of
 * the winch driver, else the one of the flight director, {@link FlightOpsService#ropeDirectionId(LocalDate)}) only
 * decides which name is shown there (see the operations settings).
 */
@Component
public class RopePlaces {

    private final FlightOpsService flightOps;
    private final OperationsSettingsService settings;
    private final ClubClock clock;

    public RopePlaces(FlightOpsService flightOps, OperationsSettingsService settings, ClubClock clock) {
        this.flightOps = flightOps;
        this.settings = settings;
        this.clock = clock;
    }

    /** Rope id → place; empty for earlier days unless the names follow the direction (the name of the rope says it all then). */
    @Transactional(readOnly = true)
    public Map<String, RopePlace> on(LocalDate date) {
        if (!settings.ropeNamesFollowDirection() && !date.equals(clock.today())) {
            return Map.of();
        }
        return settings.ropePlacesById(flightOps.ropeDirectionId(date));
    }

    /** Rope id → position its counter belongs to, only while the names follow the direction (else the name says it all). */
    @Transactional(readOnly = true)
    public Map<String, String> countedPositions() {
        Map<String, String> positions = new HashMap<>();
        if (settings.ropeNamesFollowDirection()) {
            settings.ropePlaces(null).stream().filter(place -> place.position() != null).forEach(place -> positions.put(place.ropeId(), place.position()));
        }
        return positions;
    }

    /** The rope for evaluations over several days, see {@link OperationsSettingsService#ropeLabels()}. */
    @Transactional(readOnly = true)
    public String label(WinchRope rope) {
        return settings.ropeLabels().getOrDefault(rope.getId(), rope.getName());
    }

    /** Rope id → name for texts that are read later: with the position while the names follow the direction, "links (Stoffseil)". */
    @Transactional(readOnly = true)
    public Map<String, String> labelsOn(LocalDate date) {
        if (!settings.ropeNamesFollowDirection()) {
            return Map.of();
        }
        Map<String, String> labels = new HashMap<>();
        on(date).values().forEach(place -> labels.put(place.ropeId(), OperationsSettingsService.ropeLabel(place.position(), place.rope())));
        return labels;
    }
}

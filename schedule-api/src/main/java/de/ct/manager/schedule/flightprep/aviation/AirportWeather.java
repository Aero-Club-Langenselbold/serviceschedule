package de.ct.manager.schedule.flightprep.aviation;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import de.ct.manager.schedule.flightprep.aviation.AirportReportSource.Metar;
import de.ct.manager.schedule.flightprep.aviation.AirportReportSource.Station;
import de.ct.manager.schedule.flightprep.aviation.AirportReportSource.Taf;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.settings.CallBudget;
import de.ct.manager.schedule.flightprep.settings.CallBudget.Limit;
import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceHealth;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;
import de.ct.manager.schedule.util.RequestDatabaseConnection;

/**
 * METAR and TAF around a place. The reports of the whole area are read at once and kept for some minutes in memory, for all
 * clubs of the installation; the source never learns which place somebody looks at.
 */
@Service
public class AirportWeather {

    /** {@code outdated}: the airport should have reported anew long ago. */
    public record MetarView(String report, Instant observedAt, Integer qnh, boolean outdated) {
    }

    public record TafView(String report, Instant validFrom, Instant validUntil) {
    }

    public record AirportReports(String icao, String name, int distanceKm, MetarView metar, TafView taf) {
    }

    /** {@code problem} as in the forecast; {@code loadedAt} of the METAR. */
    public record NearbyReports(String problem, Instant loadedAt, List<AirportReports> airports) {
    }

    private record Loaded(Instant at, List<Metar> metars, List<Taf> tafs) {
    }

    private static final Duration FRESH = Duration.ofMinutes(5);
    private static final Duration USABLE = Duration.ofHours(3);
    private static final Duration OUTDATED_AFTER = Duration.ofMinutes(90);
    private static final int MOST_AIRPORTS = 4;
    private static final double MOST_KM = 120;
    private static final double EARTH_KM = 6371;

    private final AirportReportSource source;
    private final InterfaceSettings settings;
    private final InterfaceHealth health;
    private final RequestDatabaseConnection databaseConnection;
    private final Map<Connection, Loaded> loaded = new ConcurrentHashMap<>();
    private final Map<Connection, CallBudget> budgets = new ConcurrentHashMap<>();

    public AirportWeather(AirportReportSource source, InterfaceSettings settings, InterfaceHealth health, RequestDatabaseConnection databaseConnection) {
        this.source = source;
        this.settings = settings;
        this.health = health;
        this.databaseConnection = databaseConnection;
    }

    /** The nearest airports with a report, up to four within 120 km. */
    public NearbyReports near(double lon, double lat) {
        Optional<Connection> connection = settings.connection(InterfaceKind.AVIATION_WEATHER);
        if (connection.isEmpty()) {
            return new NearbyReports("OFF", null, List.of());
        }
        databaseConnection.release();
        InterfaceError error = refresh(connection.get());
        Loaded reports = loaded.get(connection.get());
        String problem = error == null ? null : error.name();
        Instant now = Instant.now();
        if (reports == null || reports.at().isBefore(now.minus(USABLE))) {
            return new NearbyReports(problem, null, List.of());
        }
        Map<String, Metar> metars = reports.metars().stream().collect(Collectors.toMap(metar -> metar.station().icao(), Function.identity(), (one, other) -> one.observedAt().isBefore(other.observedAt()) ? other : one));
        Map<String, Taf> tafs = reports.tafs().stream().filter(taf -> taf.validUntil().isAfter(now))
                .collect(Collectors.toMap(taf -> taf.station().icao(), Function.identity(), (one, other) -> one.validUntil().isBefore(other.validUntil()) ? other : one));
        Map<String, Station> stations = new HashMap<>();
        metars.values().forEach(metar -> stations.put(metar.station().icao(), metar.station()));
        tafs.values().forEach(taf -> stations.putIfAbsent(taf.station().icao(), taf.station()));
        List<AirportReports> airports = stations.values().stream().filter(station -> distance(station, lon, lat) <= MOST_KM)
                .sorted(Comparator.comparingDouble(station -> distance(station, lon, lat))).limit(MOST_AIRPORTS).map(station -> {
                    Metar metar = metars.get(station.icao());
                    Taf taf = tafs.get(station.icao());
                    return new AirportReports(station.icao(), station.name(), (int) Math.round(distance(station, lon, lat)),
                            metar == null ? null : new MetarView(metar.report(), metar.observedAt(), metar.qnh(), metar.observedAt().isBefore(now.minus(OUTDATED_AFTER))),
                            taf == null ? null : new TafView(taf.report(), taf.validFrom(), taf.validUntil()));
                }).toList();
        return new NearbyReports(problem, reports.at(), airports);
    }

    /** Reads the area anew after some minutes; one at a time, the others then find it loaded. */
    private InterfaceError refresh(Connection connection) {
        CallBudget budget = budgets.computeIfAbsent(connection, key -> new CallBudget(Instant::now, new Limit(Duration.ofMinutes(1), 20)));
        synchronized (budget) {
            Loaded former = loaded.get(connection);
            if (former != null && former.at().isAfter(Instant.now().minus(FRESH))) {
                return null;
            }
            InterfaceError error = null;
            try {
                budget.take(2, 1);
                loaded.put(connection, new Loaded(Instant.now(), source.metars(connection, Box.AREA), source.tafs(connection, Box.AREA)));
            } catch (InterfaceException e) {
                error = e.error();
                budget.failed(error);
            }
            health.record(InterfaceKind.AVIATION_WEATHER, error);
            return error;
        }
    }

    /** What is too old to be shown anyway. */
    @Scheduled(fixedDelay = 1, initialDelay = 1, timeUnit = TimeUnit.HOURS)
    void forgetOld() {
        Instant before = Instant.now().minus(USABLE);
        loaded.values().removeIf(reports -> reports.at().isBefore(before));
    }

    private static double distance(Station station, double lon, double lat) {
        double phi = Math.toRadians(lat);
        double other = Math.toRadians(station.lat());
        double half = Math.pow(Math.sin((other - phi) / 2), 2) + Math.cos(phi) * Math.cos(other) * Math.pow(Math.sin(Math.toRadians(station.lon() - lon) / 2), 2);
        return 2 * EARTH_KM * Math.asin(Math.sqrt(half));
    }
}

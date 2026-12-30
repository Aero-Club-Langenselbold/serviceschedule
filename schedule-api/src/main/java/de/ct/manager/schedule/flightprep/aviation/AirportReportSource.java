package de.ct.manager.schedule.flightprep.aviation;

import java.time.Instant;
import java.util.List;

import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;

/** Where the reports of the airports come from. */
public interface AirportReportSource {

    record Station(String icao, String name, double lon, double lat) {
    }

    /** {@code qnh} in hPa, {@code null} = not reported. */
    record Metar(Station station, Instant observedAt, String report, Integer qnh) {
    }

    record Taf(Station station, Instant validFrom, Instant validUntil, String report) {
    }

    /** The newest one of every airport in the area. */
    List<Metar> metars(Connection connection, Box area) throws InterfaceException;

    List<Taf> tafs(Connection connection, Box area) throws InterfaceException;
}

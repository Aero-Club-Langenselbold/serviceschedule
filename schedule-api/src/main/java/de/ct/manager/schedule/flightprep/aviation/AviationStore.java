package de.ct.manager.schedule.flightprep.aviation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.flightprep.aviation.AviationData.Airfield;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Airspace;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.aviation.AviationData.ReportingPoint;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.AirfieldProperties;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.AirspaceProperties;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.Feature;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.FeatureCollection;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.Place;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.PlaceKind;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.ReportingPointProperties;
import de.ct.manager.schedule.tenant.CurrentTenant;
import tools.jackson.databind.json.JsonMapper;

/**
 * The aviation data of the current club. Plain JDBC without entities: thousands of rows are replaced at once and only read
 * as GeoJSON. Every statement names the club itself.
 */
@Component
public class AviationStore {

    /** More would only slow the map down; the whole of Germany has fewer airspaces. */
    static final int MAX_FEATURES = 4000;
    private static final int MAX_PLACES = 20;
    private static final int BATCH = 500;

    private final JdbcTemplate jdbc;
    private final CurrentTenant currentTenant;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public AviationStore(JdbcTemplate jdbc, CurrentTenant currentTenant) {
        this.jdbc = jdbc;
        this.currentTenant = currentTenant;
    }

    /** Replaces everything at once, readers see the old or the new data. */
    @Transactional
    public void replace(AviationData data) {
        String club = currentTenant.id();
        for (String table : List.of("flight_prep_airspace", "flight_prep_airfield", "flight_prep_reporting_point")) {
            jdbc.update("DELETE FROM " + table + " WHERE tenant_id = ?", club);
        }
        insert("flight_prep_airspace (tenant_id, id, name, country, airspace_type, airspace_class, airspace_group, lower_value, lower_unit, lower_datum, upper_value, upper_unit, upper_datum, "
                + "lower_metres, on_demand, on_request, by_notam, frequency, min_lon, min_lat, max_lon, max_lat, geometry)", data.airspaces().stream().map(airspace -> values(club, airspace)).toList());
        insert("flight_prep_airfield (tenant_id, id, name, icao, country, airfield_type, lon, lat, elevation_metres, frequency, runways, ppr, winch_only)",
                data.airfields().stream().map(airfield -> values(club, airfield)).toList());
        insert("flight_prep_reporting_point (tenant_id, id, name, country, lon, lat, compulsory, airfields)", data.reportingPoints().stream().map(point -> values(club, point)).toList());
    }

    private static Object[] values(String club, Airspace airspace) {
        VerticalLimit lower = airspace.lower();
        VerticalLimit upper = airspace.upper();
        Box box = airspace.box();
        return new Object[] { club, airspace.id(), airspace.name(), airspace.country(), airspace.type(), airspace.airspaceClass(), airspace.group().name(), lower.value(), lower.unit().name(),
                lower.datum().name(), upper.value(), upper.unit().name(), upper.datum().name(), lower.metres(), airspace.onDemand(), airspace.onRequest(), airspace.byNotam(),
                airspace.frequency(), box.west(), box.south(), box.east(), box.north(), airspace.geometry() };
    }

    private Object[] values(String club, Airfield airfield) {
        return new Object[] { club, airfield.id(), airfield.name(), airfield.icao(), airfield.country(), airfield.type(), airfield.lon(), airfield.lat(), airfield.elevationMetres(),
                airfield.frequency(), mapper.writeValueAsString(airfield.runways()), airfield.ppr(), airfield.winchOnly() };
    }

    private static Object[] values(String club, ReportingPoint point) {
        return new Object[] { club, point.id(), point.name(), point.country(), point.lon(), point.lat(), point.compulsory(), point.airfields() };
    }

    private void insert(String columns, List<Object[]> rows) {
        int count = columns.length() - columns.replace(",", "").length() + 1;
        String sql = "INSERT INTO " + columns + " VALUES (" + String.join(", ", Collections.nCopies(count, "?")) + ")";
        for (int from = 0; from < rows.size(); from += BATCH) {
            jdbc.batchUpdate(sql, rows.subList(from, Math.min(from + BATCH, rows.size())));
        }
    }

    /** The airspaces that touch the section, of these groups and (unless {@code null}) beginning at or below the height; the largest first, so small ones are drawn on top. */
    public FeatureCollection<AirspaceProperties> airspaces(Box section, Collection<AirspaceGroup> groups, Integer belowMetres) {
        List<Object> values = new ArrayList<>(List.of(currentTenant.idOrNone(), section.east(), section.west(), section.north(), section.south()));
        String sql = "SELECT * FROM flight_prep_airspace WHERE tenant_id = ? AND min_lon <= ? AND max_lon >= ? AND min_lat <= ? AND max_lat >= ?";
        if (belowMetres != null) {
            sql += " AND lower_metres <= ?";
            values.add(belowMetres);
        }
        if (!groups.isEmpty()) {
            sql += " AND airspace_group IN (" + String.join(", ", Collections.nCopies(groups.size(), "?")) + ")";
            groups.forEach(group -> values.add(group.name()));
        }
        return collection(jdbc.query(sql + " ORDER BY (max_lon - min_lon) * (max_lat - min_lat) DESC, id LIMIT " + (MAX_FEATURES + 1), (row, number) -> airspace(row), values.toArray()));
    }

    private static Feature<AirspaceProperties> airspace(ResultSet row) throws SQLException {
        String id = row.getString("id");
        return new Feature<>(id, row.getString("geometry"), new AirspaceProperties(id, row.getString("name"), row.getString("country"), row.getString("airspace_type"),
                row.getString("airspace_class"), AirspaceGroup.valueOf(row.getString("airspace_group")), limit(row, "lower"), limit(row, "upper"), row.getBoolean("on_demand"),
                row.getBoolean("on_request"), row.getBoolean("by_notam"), row.getString("frequency")));
    }

    private static VerticalLimit limit(ResultSet row, String which) throws SQLException {
        return new VerticalLimit(row.getInt(which + "_value"), VerticalLimit.Unit.valueOf(row.getString(which + "_unit")), VerticalLimit.Datum.valueOf(row.getString(which + "_datum")));
    }

    public FeatureCollection<AirfieldProperties> airfields(Box section) {
        return collection(jdbc.query("SELECT * FROM flight_prep_airfield WHERE tenant_id = ? AND lon BETWEEN ? AND ? AND lat BETWEEN ? AND ? ORDER BY id LIMIT " + (MAX_FEATURES + 1),
                (row, number) -> new Feature<>(row.getString("id"), point(row), new AirfieldProperties(row.getString("id"), row.getString("name"), row.getString("icao"), row.getString("country"),
                        row.getString("airfield_type"), row.getObject("elevation_metres", Integer.class), row.getString("frequency"), row.getString("runways"), row.getBoolean("ppr"),
                        row.getBoolean("winch_only"))),
                currentTenant.idOrNone(), section.west(), section.east(), section.south(), section.north()));
    }

    public FeatureCollection<ReportingPointProperties> reportingPoints(Box section) {
        return collection(jdbc.query("SELECT * FROM flight_prep_reporting_point WHERE tenant_id = ? AND lon BETWEEN ? AND ? AND lat BETWEEN ? AND ? ORDER BY id LIMIT " + (MAX_FEATURES + 1),
                (row, number) -> new Feature<>(row.getString("id"), point(row), new ReportingPointProperties(row.getString("id"), row.getString("name"), row.getString("country"),
                        row.getBoolean("compulsory"), row.getString("airfields"))),
                currentTenant.idOrNone(), section.west(), section.east(), section.south(), section.north()));
    }

    private static String point(ResultSet row) throws SQLException {
        return "{\"type\":\"Point\",\"coordinates\":[" + row.getDouble("lon") + "," + row.getDouble("lat") + "]}";
    }

    private static <T> FeatureCollection<T> collection(List<Feature<T>> found) {
        return found.size() > MAX_FEATURES ? new FeatureCollection<>(List.copyOf(found.subList(0, MAX_FEATURES)), true) : new FeatureCollection<>(found, false);
    }

    /** Airfields by name or ICAO code and reporting points by name, what begins with the text first. */
    public List<Place> search(String text) {
        String wanted = text.strip().toLowerCase(Locale.ROOT);
        String escaped = wanted.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        String begins = escaped + "%";
        String contains = "%" + escaped + "%";
        String club = currentTenant.idOrNone();
        List<Place> places = new ArrayList<>(jdbc.query("SELECT id, name, icao, country, lon, lat FROM flight_prep_airfield WHERE tenant_id = ? AND (LOWER(name) LIKE ? ESCAPE '!' OR LOWER(icao) LIKE ? ESCAPE '!') "
                + "ORDER BY CASE WHEN LOWER(icao) = ? THEN 0 WHEN LOWER(name) LIKE ? ESCAPE '!' THEN 1 ELSE 2 END, name, id LIMIT " + MAX_PLACES,
                (row, number) -> new Place(PlaceKind.AIRFIELD, row.getString(1), row.getString(2), row.getString(3), row.getString(4), row.getDouble(5), row.getDouble(6)), club, contains, begins,
                wanted, begins));
        if (places.size() < MAX_PLACES) {
            places.addAll(jdbc.query("SELECT id, name, airfields, country, lon, lat FROM flight_prep_reporting_point WHERE tenant_id = ? AND LOWER(name) LIKE ? ESCAPE '!' "
                    + "ORDER BY CASE WHEN LOWER(name) LIKE ? ESCAPE '!' THEN 0 ELSE 1 END, name, id LIMIT " + (MAX_PLACES - places.size()),
                    (row, number) -> new Place(PlaceKind.REPORTING_POINT, row.getString(1), row.getString(2), row.getString(3), row.getString(4), row.getDouble(5), row.getDouble(6)), club,
                    contains, begins));
        }
        return places;
    }
}

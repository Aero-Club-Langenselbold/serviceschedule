package de.ct.manager.schedule.flightprep.aviation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.util.GeometryFixer;
import org.locationtech.jts.linearref.LengthIndexedLine;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.AirspaceProperties;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.Feature;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.FeatureCollection;
import de.ct.manager.schedule.flightprep.settings.FlightPrepInterface;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Which airspaces a route crosses or passes closely, leg by leg. Whatever is uncertain counts as {@link Relation#NEAR}: it
 * rather names one too many than leaves one out.
 */
@Component
public class RouteAirspaces {

    /** Nobody flies a leg more exactly than this. */
    static final double SIDE_MARGIN_KM = 2;
    /** Also what flight levels move at an unusual air pressure (8 m per hPa). */
    static final int HEIGHT_MARGIN_METRES = 300;
    /** Limits above ground lie higher by the height of the ground, which is not known here: up to the highest peak of the Alps. */
    private static final int HIGHEST_GROUND_METRES = 4810;

    private static final double EARTH_RADIUS_KM = 6371.0088;
    private static final double KM_PER_DEGREE = Math.toRadians(1) * EARTH_RADIUS_KM;
    /** Between them the leg is drawn straight, the difference to the great circle is a few metres. */
    private static final double STEP_KM = 10;

    private static final GeometryFactory GEOMETRY = new GeometryFactory();

    private final AviationStore store;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public RouteAirspaces(AviationStore store) {
        this.store = store;
    }

    public record Position(@DecimalMin("-180") @DecimalMax("180") double lon, @DecimalMin("-85") @DecimalMax("85") double lat) {
    }

    /** {@code altitude} in metres above sea level, {@code null} = not planned yet. */
    public record CheckedLeg(@NotNull @Valid Position from, @NotNull @Valid Position to, @Min(0) @Max(15000) Integer altitude) {

        private static final double MAX_DEGREES = 30;

        /** Longer ones are no flight of a glider and would only be expensive. */
        @AssertTrue(message = "leg too long")
        public boolean isShort() {
            return from == null || to == null || Math.abs(from.lon - to.lon) <= MAX_DEGREES && Math.abs(from.lat - to.lat) <= MAX_DEGREES;
        }
    }

    public record CheckRequest(@NotNull @Size(min = 1, max = 99) List<@NotNull @Valid CheckedLeg> legs) {
    }

    /**
     * {@code INSIDE}: at the planned altitude within the limits. {@code NEAR}: close to them, only beside the route or not to be
     * told because the limit counts from the ground. {@code BELOW}, {@code ABOVE}: the route passes below or above the
     * airspace. {@code UNKNOWN}: without a planned altitude.
     */
    public enum Relation {
        INSIDE, NEAR, UNKNOWN, BELOW, ABOVE
    }

    /** Part of a leg, from 0 (its start) to 1 (its end). */
    public record Section(double from, double to) {
    }

    /** {@code sections}: where the leg crosses it, empty when it only passes {@code distanceKm} beside it. */
    public record Crossing(AirspaceProperties airspace, Relation relation, List<Section> sections, double distanceKm) {
    }

    /** {@code truncated}: there are more airspaces than were checked. */
    public record CheckedAirspaces(List<Crossing> crossings, boolean truncated) {
    }

    /** {@code available} false: switched off or never loaded, then nothing was checked. */
    public record AirspaceCheck(boolean available, Instant loadedAt, List<CheckedAirspaces> legs) {
    }

    public AirspaceCheck check(CheckRequest request, FlightPrepInterface openAip) {
        if (!openAip.isEnabled() || openAip.getDataLoadedAt() == null) {
            return new AirspaceCheck(false, null, List.of());
        }
        return new AirspaceCheck(true, openAip.getDataLoadedAt(), request.legs().stream().map(this::check).toList());
    }

    private CheckedAirspaces check(CheckedLeg leg) {
        List<double[]> path = path(leg.from(), leg.to());
        Projection projection = Projection.at((leg.from().lat() + leg.to().lat()) / 2);
        FeatureCollection<AirspaceProperties> candidates = store.airspaces(projection.boxAround(path), List.of(), null);
        LineString line = GEOMETRY.createLineString(path.stream().map(projection::of).toArray(Coordinate[]::new));
        List<Crossing> crossings = new ArrayList<>();
        for (Feature<AirspaceProperties> feature : candidates.features()) {
            Crossing crossing = crossing(line, polygon(feature.geometry(), projection), feature.properties(), leg.altitude());
            if (crossing != null) {
                crossings.add(crossing);
            }
        }
        crossings.sort(Comparator.comparingDouble((Crossing crossing) -> crossing.sections().isEmpty() ? 2 : crossing.sections().getFirst().from())
                .thenComparing(crossing -> crossing.airspace().lower().metres()).thenComparing(crossing -> crossing.airspace().id()));
        return new CheckedAirspaces(crossings, candidates.truncated());
    }

    private static Crossing crossing(LineString line, Geometry area, AirspaceProperties airspace, Integer altitude) {
        double distance = line.distance(area);
        if (distance > SIDE_MARGIN_KM || area.isEmpty()) {
            return null;
        }
        List<Section> sections = distance > 0 ? List.of() : sections(line, area);
        Relation relation = relation(altitude, airspace.lower(), airspace.upper());
        return new Crossing(airspace, sections.isEmpty() && relation == Relation.INSIDE ? Relation.NEAR : relation, sections, distance);
    }

    private static List<Section> sections(LineString line, Geometry area) {
        double length = line.getLength();
        // both ends at the same place
        if (length == 0) {
            return List.of(new Section(0, 1));
        }
        LengthIndexedLine position = new LengthIndexedLine(line);
        Geometry inside = line.intersection(area);
        List<Section> found = new ArrayList<>();
        for (int part = 0; part < inside.getNumGeometries(); part++) {
            Coordinate[] coordinates = inside.getGeometryN(part).getCoordinates();
            double start = position.project(coordinates[0]) / length;
            double end = position.project(coordinates[coordinates.length - 1]) / length;
            found.add(new Section(Math.min(start, end), Math.max(start, end)));
        }
        found.sort(Comparator.comparingDouble(Section::from));
        // the bends of the line divide what belongs together
        List<Section> joined = new ArrayList<>();
        for (Section section : found) {
            Section last = joined.isEmpty() ? null : joined.getLast();
            if (last != null && section.from() - last.to() < 1e-6) {
                joined.set(joined.size() - 1, new Section(last.from(), Math.max(last.to(), section.to())));
            } else {
                joined.add(section);
            }
        }
        return joined;
    }

    static Relation relation(Integer altitude, VerticalLimit lower, VerticalLimit upper) {
        if (altitude == null) {
            return Relation.UNKNOWN;
        }
        // above ground the lower limit is at least this high
        if (altitude < lower.metres()) {
            return altitude < lower.metres() - HEIGHT_MARGIN_METRES ? Relation.BELOW : Relation.NEAR;
        }
        if (altitude <= upper.metres()) {
            return Relation.INSIDE;
        }
        int margin = upper.datum() == VerticalLimit.Datum.GND ? HIGHEST_GROUND_METRES : HEIGHT_MARGIN_METRES;
        return altitude > upper.metres() + margin ? Relation.ABOVE : Relation.NEAR;
    }

    /** The polygon in kilometres; broken outlines are repaired. */
    private Geometry polygon(String geoJson, Projection projection) {
        JsonNode rings = mapper.readTree(geoJson).path("coordinates");
        LinearRing outline = ring(rings.path(0), projection);
        LinearRing[] holes = new LinearRing[Math.max(0, rings.size() - 1)];
        for (int i = 0; i < holes.length; i++) {
            holes[i] = ring(rings.path(i + 1), projection);
        }
        Geometry polygon = GEOMETRY.createPolygon(outline, holes);
        return polygon.isValid() ? polygon : GeometryFixer.fix(polygon);
    }

    private static LinearRing ring(JsonNode positions, Projection projection) {
        List<Coordinate> ring = new ArrayList<>();
        positions.forEach(position -> ring.add(projection.of(new double[] { position.path(0).asDouble(), position.path(1).asDouble() })));
        if (!ring.isEmpty() && !ring.getFirst().equals2D(ring.getLast())) {
            ring.add(ring.getFirst());
        }
        // JTS takes no ring of less than four positions
        return GEOMETRY.createLinearRing(ring.size() < 4 ? new Coordinate[0] : ring.toArray(Coordinate[]::new));
    }

    /**
     * Kilometres on a flat map around the leg. Its scale is the same everywhere, so what crosses on the globe crosses here as
     * well; only the width of the margin is a little off away from the middle.
     */
    private record Projection(double kmPerLon) {

        static Projection at(double middleLat) {
            return new Projection(KM_PER_DEGREE * Math.cos(Math.toRadians(middleLat)));
        }

        Coordinate of(double[] position) {
            return new Coordinate(position[0] * kmPerLon, position[1] * KM_PER_DEGREE);
        }

        Box boxAround(List<double[]> path) {
            // twice the margin: the flat map is a little off
            double lon = 2 * SIDE_MARGIN_KM / kmPerLon;
            double lat = 2 * SIDE_MARGIN_KM / KM_PER_DEGREE;
            return new Box(path.stream().mapToDouble(position -> position[0]).min().orElseThrow() - lon, path.stream().mapToDouble(position -> position[1]).min().orElseThrow() - lat,
                    path.stream().mapToDouble(position -> position[0]).max().orElseThrow() + lon, path.stream().mapToDouble(position -> position[1]).max().orElseThrow() + lat);
        }
    }

    /** Positions along the great circle, the shortest way. */
    static List<double[]> path(Position from, Position to) {
        double[] a = vector(from);
        double[] b = vector(to);
        double angle = Math.atan2(length(cross(a, b)), a[0] * b[0] + a[1] * b[1] + a[2] * b[2]);
        int steps = Math.max(1, (int) Math.ceil(angle * EARTH_RADIUS_KM / STEP_KM));
        List<double[]> path = new ArrayList<>();
        path.add(new double[] { from.lon(), from.lat() });
        for (int step = 1; step < steps; step++) {
            double share = (double) step / steps;
            double ofA = Math.sin((1 - share) * angle) / Math.sin(angle);
            double ofB = Math.sin(share * angle) / Math.sin(angle);
            double x = ofA * a[0] + ofB * b[0];
            double y = ofA * a[1] + ofB * b[1];
            double z = ofA * a[2] + ofB * b[2];
            path.add(new double[] { Math.toDegrees(Math.atan2(y, x)), Math.toDegrees(Math.atan2(z, Math.hypot(x, y))) });
        }
        path.add(new double[] { to.lon(), to.lat() });
        return path;
    }

    private static double[] vector(Position position) {
        double lon = Math.toRadians(position.lon());
        double lat = Math.toRadians(position.lat());
        return new double[] { Math.cos(lat) * Math.cos(lon), Math.cos(lat) * Math.sin(lon), Math.sin(lat) };
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[] { a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0] };
    }

    private static double length(double[] vector) {
        return Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
    }
}

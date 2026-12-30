package de.ct.manager.schedule.flightprep.aviation;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/** What is loaded from openAIP, ready to be stored. */
public record AviationData(List<Airspace> airspaces, List<Airfield> airfields, List<ReportingPoint> reportingPoints) {

    /** The box around a geometry, or the section of a map; longitudes and latitudes in degrees (WGS84). */
    public record Box(double west, double south, double east, double north) {

        /**
         * What is loaded: Germany and its neighbours as far as the weather model ICON-D2 reaches.
         */
        public static final Box AREA = new Box(-3.95, 43.15, 20.35, 58.1);

        private static final Pattern NUMBER = Pattern.compile("-?\\d{1,3}(\\.\\d{1,20})?");

        /** "west,south,east,north" in degrees, empty when it is something else. */
        public static Optional<Box> of(String text) {
            String[] parts = text.split(",", -1);
            if (parts.length != 4 || !Arrays.stream(parts).allMatch(part -> NUMBER.matcher(part).matches())) {
                return Optional.empty();
            }
            Box box = new Box(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
            return box.west <= box.east && box.south <= box.north ? Optional.of(box) : Optional.empty();
        }

        boolean overlaps(Box other) {
            return west <= other.east && other.west <= east && south <= other.north && other.south <= north;
        }

        public boolean contains(double lon, double lat) {
            return lon >= west && lon <= east && lat >= south && lat <= north;
        }
    }

    /** {@code geometry}: GeoJSON. {@code airspaceClass}: A to G or {@code UNCLASSIFIED}. */
    public record Airspace(String id, String name, String country, String type, String airspaceClass, AirspaceGroup group, VerticalLimit lower, VerticalLimit upper,
            boolean onDemand, boolean onRequest, boolean byNotam, String frequency, Box box, String geometry) {
    }

    /** {@code designators}: both directions, e.g. "07/25". {@code lengthMetres} may be {@code null}. */
    public record Runway(String designators, Integer lengthMetres, Surface surface) {
    }

    public enum Surface {
        PAVED, GRASS, OTHER, UNKNOWN
    }

    public record Airfield(String id, String name, String icao, String country, String type, double lon, double lat, Integer elevationMetres, String frequency,
            List<Runway> runways, boolean ppr, boolean winchOnly) {
    }

    /** {@code airfields}: the names of the airfields it belongs to. */
    public record ReportingPoint(String id, String name, String country, double lon, double lat, boolean compulsory, String airfields) {
    }
}

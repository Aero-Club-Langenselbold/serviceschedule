package de.ct.manager.schedule.flightprep.aviation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import de.ct.manager.schedule.flightprep.aviation.AviationData.Airfield;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Airspace;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.aviation.AviationData.ReportingPoint;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Runway;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Surface;
import tools.jackson.databind.JsonNode;

/**
 * Translates the records of the openAIP core API (https://docs.openaip.net) with its numbers for types, classes and units.
 * Empty for a record without what the map needs, or outside of the area.
 */
@Component
class OpenAipReader {

    // the position in the list is the number openAIP uses
    private static final List<String> AIRSPACE_TYPES = List.of("OTHER", "RESTRICTED", "DANGER", "PROHIBITED", "CTR", "TMZ", "RMZ", "TMA", "TRA", "TSA", "FIR", "UIR", "ADIZ", "ATZ",
            "MATZ", "AIRWAY", "MTR", "ALERT", "WARNING", "PROTECTED", "HTZ", "GLIDING_SECTOR", "TRP", "TIZ", "TIA", "MTA", "CTA", "ACC", "AERIAL_SPORT", "LOW_OVERFLIGHT", "MRT", "TFR",
            "VFR_SECTOR", "FIS", "LTA", "UTA", "MCTR");
    private static final List<String> CLASSES = List.of("A", "B", "C", "D", "E", "F", "G");
    static final String UNCLASSIFIED = "UNCLASSIFIED";
    private static final List<String> AIRFIELD_TYPES = List.of("AIRPORT", "GLIDER_SITE", "AIRFIELD", "INTERNATIONAL_AIRPORT", "MILITARY_HELIPORT", "MILITARY_AERODROME", "ULTRALIGHT_SITE",
            "HELIPORT", "CLOSED", "IFR_AIRFIELD", "WATER_AIRFIELD", "LANDING_STRIP", "AGRICULTURAL_STRIP", "ALTIPORT");
    private static final int GRASS = 2;
    private static final int UNKNOWN_SURFACE = 22;
    private static final List<Integer> PAVED = List.of(0, 1, 5, 6, 7, 8, 21);

    Optional<Airspace> airspace(JsonNode item, String country) {
        String id = text(item.path("_id"), 36);
        VerticalLimit lower = limit(item.path("lowerLimit"));
        VerticalLimit upper = limit(item.path("upperLimit"));
        if (id == null || lower == null || upper == null || !"Polygon".equals(item.path("geometry").path("type").asString(""))) {
            return Optional.empty();
        }
        double[] box = { 180, 90, -180, -90 };
        String rings = rings(item.path("geometry").path("coordinates"), box);
        Box around = new Box(box[0], box[1], box[2], box[3]);
        if (rings == null || !around.overlaps(Box.AREA)) {
            return Optional.empty();
        }
        String type = named(AIRSPACE_TYPES, item.path("type"), "OTHER");
        String airspaceClass = named(CLASSES, item.path("icaoClass"), UNCLASSIFIED);
        return Optional.of(new Airspace(id, name(item, type), country, type, airspaceClass, AirspaceGroup.of(type, airspaceClass), lower, upper,
                item.path("onDemand").asBoolean(false), item.path("onRequest").asBoolean(false), item.path("byNotam").asBoolean(false), frequency(item), around,
                "{\"type\":\"Polygon\",\"coordinates\":" + rings + "}"));
    }

    Optional<Airfield> airfield(JsonNode item, String country) {
        String id = text(item.path("_id"), 36);
        double[] position = position(item.path("geometry").path("coordinates"));
        if (id == null || position == null || !Box.AREA.contains(position[0], position[1])) {
            return Optional.empty();
        }
        String type = named(AIRFIELD_TYPES, item.path("type"), "AIRFIELD");
        JsonNode elevation = item.path("elevation").path("value");
        return Optional.of(new Airfield(id, name(item, type), text(item.path("icaoCode"), 10), country, type, position[0], position[1],
                elevation.isNumber() ? (int) Math.round(elevation.asDouble()) : null, frequency(item), runways(item.path("runways")), item.path("ppr").asBoolean(false),
                item.path("winchOnly").asBoolean(false)));
    }

    /** {@code airfields}: the names of the airfields by id. */
    Optional<ReportingPoint> reportingPoint(JsonNode item, String country, Map<String, String> airfields) {
        String id = text(item.path("_id"), 36);
        double[] position = position(item.path("geometry").path("coordinates"));
        if (id == null || position == null || !Box.AREA.contains(position[0], position[1])) {
            return Optional.empty();
        }
        String names = item.path("airports").valueStream().map(airfield -> airfields.get(airfield.asString(""))).filter(Objects::nonNull).distinct().sorted()
                .collect(Collectors.joining(", "));
        return Optional.of(new ReportingPoint(id, name(item, "–"), country, position[0], position[1], item.path("compulsory").asBoolean(false), names.isEmpty() ? null : cut(names, 300)));
    }

    private static String named(List<String> names, JsonNode number, String otherwise) {
        int index = number.asInt(-1);
        return index >= 0 && index < names.size() ? names.get(index) : otherwise;
    }

    private static String name(JsonNode item, String otherwise) {
        String name = text(item.path("name"), 200);
        return name == null ? otherwise : name;
    }

    private static String text(JsonNode node, int length) {
        String value = node.isString() ? node.asString().strip() : "";
        return value.isEmpty() ? null : cut(value, length);
    }

    private static String cut(String value, int length) {
        return value.length() > length ? value.substring(0, length) : value;
    }

    /** The primary one with its name, e.g. "118.500 Langen Information". */
    private static String frequency(JsonNode item) {
        List<JsonNode> all = item.path("frequencies").valueStream().filter(frequency -> text(frequency.path("value"), 20) != null).toList();
        return all.stream().filter(frequency -> frequency.path("primary").asBoolean(false)).findFirst().or(() -> all.stream().findFirst()).map(frequency -> {
            String name = text(frequency.path("name"), 79);
            return text(frequency.path("value"), 20) + (name == null ? "" : " " + name);
        }).orElse(null);
    }

    /** {@code null} for units and references openAIP does not define. */
    static VerticalLimit limit(JsonNode node) {
        VerticalLimit.Unit unit = switch (node.path("unit").asInt(-1)) {
            case 0 -> VerticalLimit.Unit.M;
            case 1 -> VerticalLimit.Unit.FT;
            case 6 -> VerticalLimit.Unit.FL;
            default -> null;
        };
        VerticalLimit.Datum datum = switch (node.path("referenceDatum").asInt(-1)) {
            case 0 -> VerticalLimit.Datum.GND;
            case 1 -> VerticalLimit.Datum.MSL;
            case 2 -> VerticalLimit.Datum.STD;
            default -> null;
        };
        return unit == null || datum == null || !node.path("value").isNumber() ? null : new VerticalLimit(node.path("value").asInt(), unit, datum);
    }

    private static double[] position(JsonNode coordinates) {
        if (coordinates.size() < 2 || !coordinates.get(0).isNumber() || !coordinates.get(1).isNumber()) {
            return null;
        }
        double lon = coordinates.get(0).asDouble();
        double lat = coordinates.get(1).asDouble();
        return Math.abs(lon) <= 180 && Math.abs(lat) <= 90 ? new double[] { rounded(lon).doubleValue(), rounded(lat).doubleValue() } : null;
    }

    /** About a metre. */
    private static BigDecimal rounded(double degrees) {
        return BigDecimal.valueOf(degrees).setScale(5, RoundingMode.HALF_UP).stripTrailingZeros();
    }

    /** Written anew from numbers only, as it is handed out as it is stored; {@code null} unless every ring is closed with at least three corners. */
    private static String rings(JsonNode polygon, double[] box) {
        List<String> rings = new ArrayList<>();
        for (JsonNode ring : polygon) {
            List<String> corners = new ArrayList<>();
            for (JsonNode corner : ring) {
                double[] position = position(corner);
                if (position == null) {
                    return null;
                }
                box[0] = Math.min(box[0], position[0]);
                box[1] = Math.min(box[1], position[1]);
                box[2] = Math.max(box[2], position[0]);
                box[3] = Math.max(box[3], position[1]);
                corners.add("[" + rounded(position[0]).toPlainString() + "," + rounded(position[1]).toPlainString() + "]");
            }
            if (corners.size() < 4 || !corners.getFirst().equals(corners.getLast())) {
                return null;
            }
            rings.add("[" + String.join(",", corners) + "]");
        }
        return rings.isEmpty() ? null : "[" + String.join(",", rings) + "]";
    }

    /** openAIP lists every direction, here a runway is one entry; closed ones are left out. The main runway comes first. */
    private static List<Runway> runways(JsonNode list) {
        Map<String, JsonNode> open = new LinkedHashMap<>();
        list.valueStream().filter(runway -> runway.path("operations").asInt(0) != 2 && text(runway.path("designator"), 10) != null)
                .sorted((first, second) -> Boolean.compare(second.path("mainRunway").asBoolean(false), first.path("mainRunway").asBoolean(false)))
                .forEach(runway -> open.putIfAbsent(text(runway.path("designator"), 10), runway));
        List<Runway> runways = new ArrayList<>();
        while (!open.isEmpty()) {
            String designator = open.keySet().iterator().next();
            JsonNode runway = open.remove(designator);
            String other = opposite(designator);
            boolean both = other != null && open.remove(other) != null;
            JsonNode length = runway.path("dimension").path("length").path("value");
            runways.add(new Runway(both ? designator.compareTo(other) < 0 ? designator + "/" + other : other + "/" + designator : designator,
                    length.isNumber() && length.asInt() > 0 ? length.asInt() : null, surface(runway.path("surface").path("mainComposite").asInt(UNKNOWN_SURFACE))));
        }
        return runways;
    }

    private static Surface surface(int composite) {
        return composite == GRASS ? Surface.GRASS : composite == UNKNOWN_SURFACE ? Surface.UNKNOWN : PAVED.contains(composite) ? Surface.PAVED : Surface.OTHER;
    }

    /** "07L" → "25R"; {@code null} for anything that is no direction. */
    private static String opposite(String designator) {
        if (!designator.matches("[0-3][0-9][LRC]?")) {
            return null;
        }
        int direction = (Integer.parseInt(designator.substring(0, 2)) + 17) % 36 + 1;
        String side = designator.substring(2);
        return String.format("%02d", direction) + (side.equals("L") ? "R" : side.equals("R") ? "L" : side);
    }
}

package de.ct.manager.schedule.flightprep.aviation;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonRawValue;

public final class AviationDtos {

    private AviationDtos() {
    }

    /**
     * What the page needs to draw the map. An address is {@code null} while it is switched off. The browser loads
     * {@code baseMap} and {@code terrain} itself.
     */
    public record MapInfo(String baseMap, String terrain, String aipLink, AviationInfo aviation) {
    }

    /** {@code loadedAt} {@code null}: nothing loaded yet. {@code outdated}: the nightly import has failed for days. */
    public record AviationInfo(boolean enabled, Instant loadedAt, boolean outdated) {
    }

    /** GeoJSON; {@code truncated}: there is more in this section than the answer holds. */
    public record FeatureCollection<T>(String type, List<Feature<T>> features, boolean truncated) {
        FeatureCollection(List<Feature<T>> features, boolean truncated) {
            this("FeatureCollection", features, truncated);
        }
    }

    public record Feature<T>(String type, String id, @JsonRawValue String geometry, T properties) {
        Feature(String id, String geometry, T properties) {
            this("Feature", id, geometry, properties);
        }
    }

    /** {@code id} again: MapLibre only keeps numbers as id of a feature. */
    public record AirspaceProperties(String id, String name, String country, String type, String airspaceClass, AirspaceGroup group, VerticalLimit lower, VerticalLimit upper,
            boolean onDemand, boolean onRequest, boolean byNotam, String frequency) {
    }

    /** {@code runways}: list of {@code { designators, lengthMetres, surface }}. */
    public record AirfieldProperties(String id, String name, String icao, String country, String type, Integer elevationMetres, String frequency, @JsonRawValue String runways, boolean ppr,
            boolean winchOnly) {
    }

    public record ReportingPointProperties(String id, String name, String country, boolean compulsory, String airfields) {
    }

    public enum PlaceKind {
        AIRFIELD, REPORTING_POINT
    }

    /** {@code detail}: ICAO code of an airfield, airfields of a reporting point. */
    public record Place(PlaceKind kind, String id, String name, String detail, String country, double lon, double lat) {
    }
}

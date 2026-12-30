package de.ct.manager.schedule.flightprep.forecast;

import java.util.List;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonInclude;

import de.ct.manager.schedule.flightprep.forecast.ThermalValue.CloudSource;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue.ThermalHint;

/** What the map shows of the thermals, with its colours: the tiles and the legend of the page take them from here. */
public enum ThermalLayer {
    /** m/s */
    CLIMB(ThermalValue.CLIMB, true, climbs()),
    /** m above sea level */
    CEILING(ThermalValue.CEILING, true, heights()),
    /** Of every convective cloud, whether a glider can use it or not. */
    CLOUD_BASE(ThermalValue.CLOUD_BASE, true, heights(), new Step(null, CloudSource.BLUE.name(), 0xF2A600)),
    /** Every cloud: its colour is the climb below it (m/s), the more of the sky it covers the stronger, though never so weak that it looks like another climb, see {@link #DENSITY}. */
    COVER(ThermalValue.COVER, true, withoutClimb()),
    /** One colour per {@link ThermalHint}. */
    HINTS(ThermalValue.HINT, false, List.of(new Step(null, ThermalHint.SPREADING.name(), 0x00B894), new Step(null, ThermalHint.SHOWERS.name(), 0x257DE0),
            new Step(null, ThermalHint.THUNDERSTORMS.name(), 0xF47230)));

    /** The colour from a value up to the next step, or for one {@code code}. */
    public record Step(@JsonInclude(JsonInclude.Include.NON_NULL) Double from, @JsonInclude(JsonInclude.Include.NON_NULL) String code, int rgb) {
    }

    /** How strong the colour is from a cover in percent on (steps of eighths); below the first one there is nothing to see. */
    public record Density(double from, double opacity) {
    }

    static final List<Density> DENSITY = List.of(new Density(12.5, 0.6), new Density(37.5, 0.75), new Density(62.5, 0.9), new Density(87.5, 1));
    static final String NO_CLIMB = "NO_CLIMB";

    private final ThermalValue value;
    private final boolean smooth;
    private final List<Step> steps;
    /** Where there is no value but blue thermals. */
    private final Step blue;

    ThermalLayer(ThermalValue value, boolean smooth, List<Step> steps) {
        this(value, smooth, steps, null);
    }

    ThermalLayer(ThermalValue value, boolean smooth, List<Step> steps, Step blue) {
        this.value = value;
        this.smooth = smooth;
        this.steps = steps;
        this.blue = blue;
    }

    private static Step from(double value, int rgb) {
        return new Step(value, null, rgb);
    }

    private static List<Step> climbs() {
        return List.of(from(0.05, 0xFBD9BD), from(0.5, 0xF7B384), from(1, 0xF08A4B), from(1.5, 0xD96420), from(2, 0xAB4510), from(3, 0x74290A));
    }

    private static List<Step> withoutClimb() {
        return Stream.concat(Stream.of(new Step(null, NO_CLIMB, 0x8A94A6)), climbs().stream()).toList();
    }

    private static List<Step> heights() {
        return List.of(from(-500, 0xE4DCFB), from(1000, 0xC3B4F4), from(1500, 0x9F89EC), from(2000, 0x7C5FE0), from(2500, 0x5B3DC4), from(3000, 0x3C2491));
    }

    ThermalValue value() {
        return value;
    }

    /** The second grid it needs beside its {@link #value()}, or {@code null}. */
    ThermalValue second() {
        return this == COVER ? ThermalValue.CLIMB : blue != null ? ThermalValue.CLOUD_SOURCE : null;
    }

    List<Density> densities() {
        return this == COVER ? DENSITY : List.of();
    }

    /** Between the centres of the cells it is a mean of them. */
    boolean isSmooth() {
        return smooth;
    }

    List<Step> steps() {
        return steps;
    }

    Step blue() {
        return blue;
    }
}

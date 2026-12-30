package de.ct.manager.schedule.flightprep.forecast;

import java.time.Instant;
import java.util.List;

import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.RunInfo;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue.CloudSource;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue.ThermalHint;

/** The thermals as the pages get them; {@code problem} as in {@link ForecastDtos}. Everything is an estimate. */
public final class ThermalDtos {

    private ThermalDtos() {
    }

    /**
     * {@code interpolated}: the model does not calculate that hour, it lies between two that it does. {@code uncertain}: from
     * the third day on.
     */
    public record ThermalStep(Instant at, WeatherModel model, Instant run, boolean interpolated, boolean uncertain) {
    }

    /** {@code from} or {@code code}, {@code color}: #rrggbb. */
    public record LegendStep(Double from, String code, String color) {
    }

    /** {@code densities}: how strong the colours are by the cover in percent, empty for layers without. */
    public record LayerInfo(ThermalLayer layer, List<LegendStep> legend, List<ThermalLayer.Density> densities) {
    }

    /**
     * {@code steps}: the hours there are maps for, empty until the first run is loaded. {@code ownSink}: what was taken off
     * the rising air for the climb, in m/s. {@code maxZoom}: of the tiles.
     */
    public record ThermalTimeline(String problem, List<RunInfo> runs, List<ThermalStep> steps, List<LayerInfo> layers, double ownSink, int maxZoom) {
    }

    /**
     * Climb in m/s (0: nothing usable), heights in m above sea level, temperatures in °C, covers in percent, {@code heat} in
     * W/m², {@code cape} in J/kg, {@code rain} in mm/h. {@code condensation}: the rule of thumb, to compare with the cloud
     * base. {@code null}: not known, or there is none.
     */
    public record ThermalHour(ThermalStep step, Double climb, Integer top, Integer ceiling, Integer cloudBase, CloudSource cloudSource, Integer condensation, ThermalHint hint, Integer cover,
            Integer lowCover, Integer heat, Integer cape, Double rain, Double temperature, Double dewPoint) {
    }

    /** {@code terrain}: of the model at the place. */
    public record ThermalPoint(String problem, double lon, double lat, Integer terrain, List<RunInfo> runs, List<ThermalHour> hours) {
    }
}

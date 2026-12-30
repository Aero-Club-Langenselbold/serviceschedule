package de.ct.manager.schedule.flightprep.ingest;

import static java.lang.Double.NaN;
import static java.lang.Double.isNaN;

import de.ct.manager.schedule.flightprep.forecast.ThermalValue.CloudSource;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue.ThermalHint;

/**
 * Estimates the thermals of one cell from the fields of the model. The climb is the convective velocity scale
 * (w* = (g / T x depth x heat flux)^(1/3), Deardorff) less the sink of a circling glider: a mean over a wide area, without
 * soil moisture, slopes and what the ground looks like in detail. It was not compared with flights yet.
 */
public final class ThermalEstimate {

    /** Sink of a glider while circling in m/s. */
    public static final double OWN_SINK = 1.0;

    private static final double GRAVITY = 9.81;
    /** Specific heat of air in J/(kg K), gas constant in J/(kg K). */
    private static final double HEAT_CAPACITY = 1005;
    private static final double GAS_CONSTANT = 287.05;
    private static final double KELVIN = 273.15;
    private static final double CLOUD_BASE_FACTOR = 125;
    /** Clouds of the model that lie higher above the thermals than this have another cause (m). */
    private static final double REACH = 300;
    /** Low clouds of more than five eighths while the thermals make clouds: they spread. */
    private static final double SPREAD_COVER = 62.5;
    private static final double SHOWERS_CAPE = 100;
    private static final double THUNDERSTORM_CAPE = 500;
    /** Beyond this inhibition (J/kg) the parcel does not get through on its own. */
    private static final double MOST_INHIBITION = 50;
    private static final double SHOWERS_RAIN = 0.1;

    private ThermalEstimate() {
    }

    /**
     * Heights in m above sea level, temperatures in K, {@code heatFlux} upward positive in W/m², {@code rain} in mm/h.
     * {@code convectiveBase}: {@code NaN} = no convective clouds, {@code inhibition}: {@code NaN} = the parcel never rises.
     */
    record Conditions(double terrain, double heatFlux, double dryTop, double temperature, double dewPoint, double convectiveBase, double lowCover, double cape, double inhibition, double rain) {
    }

    /** {@code climb} 0 = nothing usable; {@code top}, {@code ceiling} and {@code cloudBase} {@code NaN} without;
     * a {@code cloudBase} without usable climb has the source {@link CloudSource#OTHER} and says nothing about thermals. */
    record Thermals(double climb, double top, double ceiling, double cloudBase, double condensation, CloudSource cloudSource, ThermalHint hint) {
    }

    static Thermals of(Conditions now) {
        double condensation = now.terrain + Math.max(0, now.temperature - now.dewPoint) * CLOUD_BASE_FACTOR;
        double depth = now.dryTop - now.terrain;
        double velocity = velocityScale(now.heatFlux, depth, now.temperature, now.terrain);
        double climb = isNaN(velocity) ? NaN : Math.max(0, velocity - OWN_SINK);

        double base = NaN;
        CloudSource source = CloudSource.NONE;
        if (climb > 0) {
            if (now.convectiveBase > now.terrain && now.convectiveBase <= now.dryTop + REACH) {
                base = now.convectiveBase;
                source = CloudSource.MODEL;
            } else if (condensation <= now.dryTop) {
                base = condensation;
                source = CloudSource.RULE;
            } else {
                source = CloudSource.BLUE;
            }
        } else if (now.convectiveBase > now.terrain) {
            base = now.convectiveBase;
            source = CloudSource.OTHER;
        }
        double top = velocity > 0 ? now.dryTop : NaN;
        double ceiling = climb > 0 ? isNaN(base) ? top : Math.min(top, base) : NaN;
        return new Thermals(climb, top, ceiling, base, condensation, source, hint(now, source == CloudSource.MODEL || source == CloudSource.RULE));
    }

    /** In m/s; 0 while the ground does not heat the air. */
    static double velocityScale(double heatFlux, double depth, double temperature, double terrain) {
        if (isNaN(heatFlux) || isNaN(depth) || isNaN(temperature)) {
            return NaN;
        }
        if (heatFlux <= 0 || depth <= 0) {
            return 0;
        }
        double pressure = 101_325 * Math.pow(1 - 2.25577e-5 * terrain, 5.2559); // standard atmosphere
        double density = pressure / (GAS_CONSTANT * temperature);
        return Math.cbrt(GRAVITY / temperature * depth * heatFlux / (density * HEAT_CAPACITY));
    }

    private static ThermalHint hint(Conditions now, boolean clouds) {
        boolean released = now.inhibition <= MOST_INHIBITION;
        if (released && now.cape >= THUNDERSTORM_CAPE) {
            return ThermalHint.THUNDERSTORMS;
        }
        if (now.rain >= SHOWERS_RAIN || (released && clouds && now.cape >= SHOWERS_CAPE)) {
            return ThermalHint.SHOWERS;
        }
        return clouds && now.lowCover > SPREAD_COVER ? ThermalHint.SPREADING : ThermalHint.NONE;
    }

    /**
     * The mean over the time between two steps from the means since the start of the run: {@code earlier} after
     * {@code earlierHours}, {@code later} after {@code laterHours}.
     */
    static double meanBetween(double earlier, int earlierHours, double later, int laterHours) {
        return (later * laterHours - (earlierHours == 0 ? 0 : earlier * earlierHours)) / (laterHours - earlierHours);
    }

    static double celsius(double kelvin) {
        return kelvin - KELVIN;
    }
}

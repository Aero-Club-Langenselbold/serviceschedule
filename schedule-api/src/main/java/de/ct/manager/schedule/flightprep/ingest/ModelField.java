package de.ct.manager.schedule.flightprep.ingest;

import java.util.Arrays;
import java.util.List;

import de.ct.manager.schedule.flightprep.forecast.WeatherModel;

/**
 * The fields of the DWD the thermal maps are made of, named like there. {@code parameter}: what GRIB2 calls it
 * (discipline.category.number, which also fixes the unit); checked for every file.
 */
public enum ModelField {
    /** Centres of the cells in degrees. */
    CLAT("0.191.1", Time.CONSTANT), CLON("0.191.2", Time.CONSTANT),
    /** Terrain of the model in m above sea level. */
    HSURF("0.3.6", Time.CONSTANT),
    /** Sensible heat flux at the ground in W/m², mean since the start of the run, upward <b>negative</b>. */
    ASHFL_S("0.0.11", Time.SINCE_RUN),
    /** Top of the dry convection in m above sea level, at or below the terrain without any. */
    HTOP_DC("0.6.196", Time.MOMENT),
    /** K, 2 m above the ground. */
    T_2M("0.0.0", Time.MOMENT), TD_2M("0.0.6", Time.MOMENT),
    /** Base of the shallow convection in m above sea level, 0 = none; ICON-D2 calculates the deep one itself. */
    HBAS_SC("0.6.192", Time.MOMENT, WeatherModel.ICON_D2),
    /** Base of any convection in m above sea level, also of one high above the ground; -500 = none. */
    HBAS_CON("0.6.26", Time.MOMENT, WeatherModel.ICON_EU),
    /** Percent. */
    CLCT("0.6.1", Time.MOMENT), CLCL("0.6.22", Time.MOMENT),
    /** J/kg of a parcel of the mixed layer. */
    CAPE_ML("0.7.6", Time.MOMENT),
    /** J/kg, -999.9 = the parcel never rises by itself. */
    CIN_ML("0.7.7", Time.MOMENT),
    /** mm since the start of the run. */
    TOT_PREC("0.1.52", Time.SINCE_RUN);

    public enum Time {
        CONSTANT, MOMENT, SINCE_RUN
    }

    private final String parameter;
    private final Time time;
    /** {@code null}: both. */
    private final WeatherModel only;

    ModelField(String parameter, Time time) {
        this(parameter, time, null);
    }

    ModelField(String parameter, Time time, WeatherModel only) {
        this.parameter = parameter;
        this.time = time;
        this.only = only;
    }

    public String parameter() {
        return parameter;
    }

    public Time time() {
        return time;
    }

    static List<ModelField> of(WeatherModel model, Time time) {
        return Arrays.stream(values()).filter(field -> field.time == time && (field.only == null || field.only == model)).toList();
    }
}

package de.ct.manager.schedule.flightprep.forecast;

import java.time.Duration;
import java.time.Instant;

/** The weather models of the DWD the forecast comes from. */
public enum WeatherModel {
    /** Fine (about 2 km), Central Europe, two days. */
    ICON_D2(48, 48),
    /** Coarser (about 7 km), five days; every three hours after hour 78, what lies between would only be interpolated. */
    ICON_EU(120, 78);

    private static final int STEP_LATER = 3;

    private final int hours;
    private final int hourlyUntil;

    WeatherModel(int hours, int hourlyUntil) {
        this.hours = hours;
        this.hourlyUntil = hourlyUntil;
    }

    /** Whether a run of this model calculates that hour. */
    public boolean covers(Instant run, Instant hour) {
        long lead = Duration.between(run, hour).toHours();
        return lead >= 0 && lead <= hours && (lead <= hourlyUntil || lead % STEP_LATER == 0);
    }

    /** The calculated hour that belongs to the time from the one before it up to {@code lead}. */
    public int nextStep(int lead) {
        return lead <= hourlyUntil ? lead : Math.ceilDiv(lead, STEP_LATER) * STEP_LATER;
    }

    /** The calculated hour before {@code step}, itself a calculated one. */
    public int stepBefore(int step) {
        return step <= hourlyUntil ? step - 1 : step - STEP_LATER;
    }

    public int hours() {
        return hours;
    }
}

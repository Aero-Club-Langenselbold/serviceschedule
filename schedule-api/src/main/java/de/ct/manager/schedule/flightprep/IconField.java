package de.ct.manager.schedule.flightprep;

import java.time.Duration;
import java.time.Instant;

/**
 * One field of a DWD model (ICON-D2, ICON-EU) at one time: a value per cell of the triangular grid, in the order of the
 * cells, {@code NaN} where the model has none (the edge of ICON-D2). Units are the ones of the file:
 * {@code parameter} (discipline.category.number of GRIB2, e.g. 0.0.11) says what it is and in which unit. {@code period}:
 * the time up to {@code validAt} a mean or sum is over, zero for a moment.
 */
public record IconField(String parameter, Instant run, Instant validAt, Duration period, float[] values) {
}

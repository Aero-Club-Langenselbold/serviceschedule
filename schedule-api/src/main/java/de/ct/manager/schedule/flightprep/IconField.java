package de.ct.manager.schedule.flightprep;

import java.time.Instant;

/**
 * One field of a DWD model (ICON-D2, ICON-EU) at one time: a value per cell of the triangular grid, in the order of the
 * cells, {@code NaN} where the model has none (the edge of ICON-D2). Units are the ones of the file.
 */
public record IconField(Instant run, float[] values) {
}

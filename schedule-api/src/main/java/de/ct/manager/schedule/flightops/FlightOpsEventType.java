package de.ct.manager.schedule.flightops;

/** What happened in the flight operations; the UI and the minutes translate it. */
public enum FlightOpsEventType {
    /** The operations of the day started (again). */
    STARTED,
    /** A flight director became responsible ({@code director}). */
    DIRECTOR_TAKEN_OVER,
    /** The operating direction ({@code direction}). */
    DIRECTION_SET,
    /** A sector was released up to an altitude, by {@code contact}. */
    SECTOR_GRANTED,
    /** A release ({@code refersTo}) was withdrawn, by {@code contact} or {@code automatic}ally. */
    SECTOR_WITHDRAWN,
    /** A correction of an earlier event ({@code refersTo}): the fields it carries replace those of the original, or it is {@code voided}. */
    CORRECTED,
    /** The flight director ended the operations. */
    ENDED,
    /** The day ended while the operations ran. */
    AUTO_ENDED;

    /** Events a correction may refer to. */
    public boolean isCorrectable() {
        return this == DIRECTOR_TAKEN_OVER || this == DIRECTION_SET || this == SECTOR_GRANTED || this == SECTOR_WITHDRAWN;
    }
}

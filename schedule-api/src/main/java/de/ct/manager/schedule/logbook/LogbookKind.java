package de.ct.manager.schedule.logbook;

/** What kind of work a logbook entry documents. */
public enum LogbookKind {
    REPAIR, MAINTENANCE,
    /** A day of the winch book, written by the winch book only (see {@link LogbookEntry#getWinchDay()}). */
    WINCH_BOOK,
    /**
     * A record of the equipment that was changed or deleted, written by the application only (see {@link LogbookChanges}):
     * what was there is kept in the logbook, even once the record is gone.
     */
    CHANGE,
    /** Something that happened, with or without equipment (the only kind written by hand without equipment). */
    INCIDENT,
    /** A day of the flight operations, without equipment, written by the flight operations only (see {@link LogbookEntry#getFlightOpsDay()}). */
    FLIGHT_OPS;

    /** Whether an entry of this kind may be written without equipment. */
    public boolean allowsNoEquipment() {
        return this == INCIDENT;
    }
}

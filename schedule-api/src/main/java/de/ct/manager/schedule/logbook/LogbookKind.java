package de.ct.manager.schedule.logbook;

/** What kind of work a logbook entry documents. */
public enum LogbookKind {
    REPAIR, MAINTENANCE,
    /** A day of the winch book, written by the winch book only (see {@link LogbookEntry#getWinchDay()}). */
    WINCH_BOOK
}

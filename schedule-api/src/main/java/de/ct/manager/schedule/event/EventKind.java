package de.ct.manager.schedule.event;

/**
 * What an event is, decided when it is created. {@link #MEETING}: attendance, motions, votes and minutes, started and ended by
 * an event administrator. {@link #ACTIVITY}: camps, fly-ins, parties … with organizers, registrations and a board.
 */
public enum EventKind {
    MEETING, ACTIVITY
}

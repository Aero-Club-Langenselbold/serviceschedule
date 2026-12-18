package de.ct.manager.schedule.event;

/** An event goes through them in this order, one step at a time. */
public enum EventStatus {
    /** Every member sees name, time and place; an event is planned from the moment it is saved. */
    PLANNED,
    /** Members can join and vote. */
    RUNNING,
    /** Nothing about it changes any more. */
    ENDED
}

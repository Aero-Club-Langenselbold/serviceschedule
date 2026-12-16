package de.ct.manager.schedule.event;

/** An event goes through them in this order, one step at a time. */
public enum EventStatus {
    /** Only event administrators see it. */
    DRAFT,
    PLANNED,
    /** Members can join and vote. */
    RUNNING,
    /** Nothing about it changes any more. */
    ENDED
}

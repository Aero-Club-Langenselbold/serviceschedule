package de.ct.manager.schedule.event;

/** What the quorum of an event is given in. */
public enum QuorumType {
    COUNT,
    /** Of the members with the right to vote, rounded up. */
    PERCENT
}

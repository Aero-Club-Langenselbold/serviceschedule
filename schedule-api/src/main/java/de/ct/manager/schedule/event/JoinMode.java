package de.ct.manager.schedule.event;

/** How members join a running event. */
public enum JoinMode {
    /** Only with the code (or its QR code) shown at the event. */
    CODE,
    /** Also from the list of events, e.g. for online meetings. */
    LIST
}

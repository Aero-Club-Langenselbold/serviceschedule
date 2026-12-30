package de.ct.manager.schedule.flightprep.settings;

/** Why an interface could not be read (check constraint of {@code flight_prep_interface}, translated by the UI). */
public enum InterfaceError {
    /** The address leads into an internal network. */
    NOT_ALLOWED,
    /** The other side refuses, mostly because of the key. */
    REFUSED,
    RATE_LIMITED,
    UNREACHABLE,
    /** It answers, but not like the interface. */
    INVALID,
    /** The own server lacks the space for the data. */
    STORAGE
}

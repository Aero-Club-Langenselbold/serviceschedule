package de.ct.manager.schedule.event;

/** {@link #INVITED}: no answer yet. */
public enum RegistrationStatus {
    INVITED, ACCEPTED, MAYBE, DECLINED;

    /** Whether somebody (perhaps) comes: they see who else does. */
    boolean isComing() {
        return this == ACCEPTED || this == MAYBE;
    }
}

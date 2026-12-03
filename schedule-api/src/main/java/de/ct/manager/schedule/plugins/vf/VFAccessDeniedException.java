package de.ct.manager.schedule.plugins.vf;

/** Vereinsflieger refused a request of a signed in account (missing right, e.g. "Mitgliederdaten bearbeiten"). */
public class VFAccessDeniedException extends RuntimeException {

    public VFAccessDeniedException(String message) {
        super(message);
    }
}

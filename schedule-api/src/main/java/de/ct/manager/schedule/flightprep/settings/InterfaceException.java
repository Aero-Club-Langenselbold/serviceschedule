package de.ct.manager.schedule.flightprep.settings;

/** An interface could not be read. Carries only the reason, never the address: its query may hold a key. */
public class InterfaceException extends Exception {

    private static final long serialVersionUID = 1L;

    private final InterfaceError error;

    public InterfaceException(InterfaceError error) {
        super(error.name());
        this.error = error;
    }

    public InterfaceError error() {
        return error;
    }
}

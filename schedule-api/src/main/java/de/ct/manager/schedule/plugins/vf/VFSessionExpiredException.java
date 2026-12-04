package de.ct.manager.schedule.plugins.vf;

/**
 * There is no usable Vereinsflieger session of the sign in (none kept, e.g. after a restart, or Vereinsflieger ended
 * it): the user has to enter their Vereinsflieger credentials again.
 */
public class VFSessionExpiredException extends RuntimeException {

    public VFSessionExpiredException(String message) {
        super(message);
    }
}

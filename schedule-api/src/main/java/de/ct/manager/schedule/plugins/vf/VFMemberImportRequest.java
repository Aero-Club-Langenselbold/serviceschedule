package de.ct.manager.schedule.plugins.vf;

/**
 * The Vereinsflieger credentials used to read the member list. The account needs the Vereinsflieger right
 * "Mitgliederdaten bearbeiten". Nothing of it is stored. Without a username the Vereinsflieger session of the app sign
 * in is used.
 */
public record VFMemberImportRequest(String username, String password, String authSecret) {

    /** Whether credentials are given (else the session of the sign in is used). */
    public boolean hasCredentials() {
        return username != null && !username.isBlank();
    }

    @Override
    public String toString() {
        // never log the password
        return "VFMemberImportRequest[username=" + username + "]";
    }
}

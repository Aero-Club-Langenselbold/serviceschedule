package de.ct.manager.schedule.plugins.vf;

import jakarta.validation.constraints.NotBlank;

/**
 * The Vereinsflieger credentials used to read the member list. The account needs the Vereinsflieger right
 * "Mitgliederdaten bearbeiten". Nothing of it is stored.
 */
public record VFMemberImportRequest(@NotBlank String username, @NotBlank String password, String authSecret) {

    @Override
    public String toString() {
        // never log the password
        return "VFMemberImportRequest[username=" + username + "]";
    }
}

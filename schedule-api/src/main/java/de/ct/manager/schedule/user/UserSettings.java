package de.ct.manager.schedule.user;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** The personal settings of the signed in user. The kiosk PIN itself is never returned, only whether one is set.
 * {@code platformRoleWithheld}: the account is a super administrator, but the Vereinsflieger of one club does not open the
 * platform; the admin sign in does.
 */
public record UserSettings(String username, boolean kioskPinSet, boolean platformRoleWithheld) {

    public record KioskPinRequest(@NotNull @Pattern(regexp = "\\d{6}", message = "must be 6 digits") String pin) {
    }
}

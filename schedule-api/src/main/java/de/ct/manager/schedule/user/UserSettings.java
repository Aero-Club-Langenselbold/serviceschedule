package de.ct.manager.schedule.user;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** The personal settings of the signed in user. The kiosk PIN itself is never returned, only whether one is set.
 * {@code platformRoleWithheld}: the account is a super administrator, but the Vereinsflieger of one club does not open the
 * platform; the admin sign in does. {@code whatsAppNotifications}: the choice of the account for every club,
 * {@code whatsAppAvailable}: the current club has a gateway.
 */
public record UserSettings(String username, boolean kioskPinSet, boolean platformRoleWithheld, boolean whatsAppNotifications, boolean whatsAppAvailable) {

    public record KioskPinRequest(@NotNull @Pattern(regexp = "\\d{6}", message = "must be 6 digits") String pin) {
    }

    public record WhatsAppRequest(@NotNull Boolean enabled) {
    }
}

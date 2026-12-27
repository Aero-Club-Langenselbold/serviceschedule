package de.ct.manager.schedule.plugins.vf;

import java.time.LocalDate;
import java.util.List;

/**
 * A member of the Vereinsflieger member list ({@code user/list}), reduced to what the participant import uses. Dates
 * Vereinsflieger leaves empty ({@code 0000-00-00}) are {@code null}; the lists are never {@code null}. Of the phone numbers
 * the private one goes before the business one.
 */
public record VFMember(
        String uid,
        String firstname,
        String lastname,
        String email,
        String mobileNumber,
        String phoneNumber,
        LocalDate birthday,
        LocalDate memberBegin,
        LocalDate memberEnd,
        String memberStatus,
        List<String> roles,
        List<String> sectors,
        List<String> functions) {

    public String displayName() {
        String last = lastname == null ? "" : lastname.trim();
        String first = firstname == null ? "" : firstname.trim();
        return first.isEmpty() ? last : last + ", " + first;
    }

    @Override
    public String toString() {
        // no personal data in logs
        return "VFMember[uid=" + uid + "]";
    }
}

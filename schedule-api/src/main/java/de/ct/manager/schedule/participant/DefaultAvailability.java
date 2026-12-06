package de.ct.manager.schedule.participant;

/**
 * Default answer of a member on the dates of a plan they did not answer: "I can" ({@link #AVAILABLE}) or "I cannot"
 * ({@link #UNAVAILABLE}). Comes from the member status ({@link MemberStatus#isDefaultAvailable()}) unless the member
 * overrides it ({@link Participant#getAvailabilityOverride()}).
 */
public enum DefaultAvailability {
    AVAILABLE, UNAVAILABLE;

    public static DefaultAvailability of(boolean available) {
        return available ? AVAILABLE : UNAVAILABLE;
    }
}

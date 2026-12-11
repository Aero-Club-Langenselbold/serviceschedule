package de.ct.manager.schedule.settings;

/**
 * The range of services per plan a member gets for a newly given service (import, new member, service added in the
 * forms), set by schedule administrators: {@code minAssignments}–{@code maxAssignments} ({@code null} = no limit).
 */
public record ServiceRangeDefaults(int minAssignments, Integer maxAssignments) {

    /** Without (valid) settings: 2 to 5 per plan, the former fixed values of the import. */
    public static final ServiceRangeDefaults FALLBACK = new ServiceRangeDefaults(2, 5);
}

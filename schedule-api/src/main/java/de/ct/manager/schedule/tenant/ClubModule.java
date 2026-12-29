package de.ct.manager.schedule.tenant;

/**
 * The parts of the application a club can use or do without, switched on per club in {@code tenant_module} (names and check
 * constraint there). Members, users, settings, notifications, the bug list and the profile are no module, every club has them.
 * Which rights a module is administered with: {@code UserPermission}. The logbook is no module: every club that uses one of
 * {@link #EQUIPMENT} has it (V4.42).
 */
public enum ClubModule {
    /** Services, plans, availabilities, the own services. */
    SCHEDULE,
    /** Maintenance boards, task templates, workshop schedule. */
    MAINTENANCE,
    /** Defect book. */
    DEFECTS,
    INVENTORY,
    /** Operations checklists. */
    CHECKLISTS,
    /** Winch book and winch training. */
    WINCH,
    /** Events of the club: attendance and votes. */
    EVENTS,
    /** Map with airspaces and airfields, routes and the course calculation to prepare flights with. */
    FLIGHT_PREPARATION,
    ALARM,
    ACHIEVEMENTS,
    /** The evaluations of the modules the club uses. */
    STATISTICS;

    /** The modules with equipment or operations: one of them is enough for the logbook and the list of equipment. */
    public static final ClubModule[] EQUIPMENT = { MAINTENANCE, DEFECTS, CHECKLISTS, WINCH };
}

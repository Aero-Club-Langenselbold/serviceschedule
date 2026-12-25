package de.ct.manager.schedule.operations;

/**
 * Roles of the operations that follow from the services of a member, like the winch drivers: the services are chosen
 * per role in the operations settings ({@link OperationsRoleService}).
 */
public enum OperationsRole {
    /** "Betriebsleiter" (also "Flugleiter"): runs the flight operations of a day. */
    FLIGHT_DIRECTOR,
    /** "Fluglehrer": approves operations checklists and reads their archive. */
    FLIGHT_INSTRUCTOR
}

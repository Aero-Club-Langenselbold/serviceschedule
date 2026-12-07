package de.ct.manager.schedule.operations;

/**
 * IN_PROGRESS while members fill it in. Once one of them confirmed it complete: SUBMITTED if an operations administrator
 * has to approve it (then APPROVED), else COMPLETED right away.
 */
public enum ChecklistStatus {
    IN_PROGRESS, SUBMITTED, APPROVED, COMPLETED
}

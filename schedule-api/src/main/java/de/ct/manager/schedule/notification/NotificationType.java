package de.ct.manager.schedule.notification;

public enum NotificationType {
    /** A defect of the defect book was assigned to the user. */
    DEFECT_ASSIGNED,
    /** An operations checklist was confirmed complete and waits for the approval of an operations administrator. */
    CHECKLIST_SUBMITTED,
    /** A bug report or feature request was created; sent to the administrators. */
    REQUEST_CREATED,
    /** The status of a bug report or feature request was changed; sent to its author. */
    REQUEST_STATUS_CHANGED
}

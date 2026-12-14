package de.ct.manager.schedule.notification;

import de.ct.manager.schedule.tenant.ClubModule;

public enum NotificationType {
    /** A defect of the defect book was assigned to the user. */
    DEFECT_ASSIGNED(ClubModule.DEFECTS),
    /** An operations checklist was confirmed complete and waits for the approval of an operations administrator. */
    CHECKLIST_SUBMITTED(ClubModule.CHECKLISTS),
    /** A bug report or feature request was created; sent to the administrators. */
    REQUEST_CREATED(null),
    /** The status of a bug report or feature request was changed; sent to its author. */
    REQUEST_STATUS_CHANGED(null);

    private final ClubModule module;

    NotificationType(ClubModule module) {
        this.module = module;
    }

    /** The module it tells about, {@code null} for what every club has. */
    public ClubModule getModule() {
        return module;
    }
}

package de.ct.manager.schedule.notification;

import java.util.EnumSet;
import java.util.Set;

import de.ct.manager.schedule.tenant.ClubModule;

public enum NotificationType {
    /** A defect of the defect book was assigned to the user. */
    DEFECT_ASSIGNED(ClubModule.DEFECTS),
    /** A defect was reported and assigned to nobody; sent to the maintenance administrators. */
    DEFECT_REPORTED(ClubModule.DEFECTS),
    /** An operations checklist was confirmed complete and waits for the approval of an operations administrator. */
    CHECKLIST_SUBMITTED(ClubModule.CHECKLISTS),
    /** A bug report or feature request was created; sent to the administrators. */
    REQUEST_CREATED(null),
    /** The status of a bug report or feature request was changed; sent to its author. */
    REQUEST_STATUS_CHANGED(null),
    /** An event was created (the name is the one of the former step "publish"); sent to every member who signed in before. */
    EVENT_PUBLISHED(ClubModule.EVENTS),
    /** A poll was opened; sent to the participants who can vote in it with their device. */
    EVENT_POLL_OPENED(ClubModule.EVENTS),
    /** An event is deleted by itself soon; this and the following ones are sent to the event administrators. */
    EVENT_DELETION_DUE(ClubModule.EVENTS),
    /** An ended event is kept beyond its time because its minutes were neither saved nor waived. */
    EVENT_PROTOCOL_MISSING(ClubModule.EVENTS),
    /** An event is over, but nobody ended it. */
    EVENT_NOT_ENDED(ClubModule.EVENTS),
    /** Invited to an activity or entered as taking part; this and the following ones are personal and also go out by WhatsApp. */
    EVENT_INVITED(ClubModule.EVENTS),
    /** The user organizes an activity from now on. */
    EVENT_ORGANIZER_ADDED(ClubModule.EVENTS),
    /** An activity was cancelled; sent to everybody invited who did not decline. */
    EVENT_CANCELLED(ClubModule.EVENTS),
    /** A task of the board of an activity was assigned to the user. */
    EVENT_TASK_ASSIGNED(ClubModule.EVENTS),
    /** A source of the flight preparation has not answered for about a day; sent to its administrators. */
    FLIGHT_DATA_MISSING(ClubModule.FLIGHT_PREPARATION);

    /** The ones about events that only show in the header. */
    private static final Set<NotificationType> HEADER_ONLY = EnumSet.of(EVENT_PUBLISHED, EVENT_POLL_OPENED, EVENT_DELETION_DUE, EVENT_PROTOCOL_MISSING, EVENT_NOT_ENDED);

    private final ClubModule module;

    NotificationType(ClubModule module) {
        this.module = module;
    }

    /** The module it tells about, {@code null} for what every club has. */
    public ClubModule getModule() {
        return module;
    }

    /** Whether it also goes out by WhatsApp: everything except what concerns the meetings and the reminders of event administrators. */
    public boolean isSentByWhatsApp() {
        return !HEADER_ONLY.contains(this);
    }
}

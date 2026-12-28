package de.ct.manager.schedule.notification;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import de.ct.manager.schedule.maintenance.DefectStatus;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.operations.ChecklistKind;
import de.ct.manager.schedule.operations.ChecklistStatus;
import de.ct.manager.schedule.request.RequestStatus;
import de.ct.manager.schedule.request.RequestType;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record DefectSummary(String id, String title, String aircraftId, String aircraftLabel, DefectStatus status) {
    }

    public record ChecklistRef(String id, String aircraftId, String registration, ChecklistKind kind, LocalDate date, ChecklistStatus status) {
    }

    /** A bug report or feature request; status: REQUEST_STATUS_CHANGED the status it was set to, else the current one. */
    public record RequestRef(String id, String headline, RequestType type, RequestStatus status) {
    }

    /** question: only for EVENT_POLL_OPENED, task: only for EVENT_TASK_ASSIGNED. */
    public record EventRef(String id, String name, LocalDateTime startsAt, String question, TaskRef task) {
    }

    public record TaskRef(String id, String title) {
    }

    /** defect for DEFECT_*, checklist for CHECKLIST_SUBMITTED, request for REQUEST_CREATED and REQUEST_STATUS_CHANGED, event for EVENT_*. */
    public record NotificationResponse(String id, NotificationType type, Instant createdAt, boolean read, Person actor, DefectSummary defect,
            ChecklistRef checklist, RequestRef request, EventRef event) {
    }

    /** The latest notifications of the user and how many of all their notifications are unread. */
    public record NotificationsResponse(long unreadCount, List<NotificationResponse> items) {
    }
}

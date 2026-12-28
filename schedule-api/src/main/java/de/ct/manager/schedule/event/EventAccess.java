package de.ct.manager.schedule.event;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserPermission;
import de.ct.manager.schedule.util.ClubClock;

/**
 * Who may do what with an event, and the line between meetings and activities: what one of them does not have answers
 * {@code 409} for the other one. Event administrators manage everything, organizers only their own activities.
 */
@Component
public class EventAccess {

    private final ClubEventRepository events;
    private final MaintenanceAccess access;
    private final ClubClock clock;
    private final NotificationService notifications;

    EventAccess(ClubEventRepository events, MaintenanceAccess access, ClubClock clock, NotificationService notifications) {
        this.events = events;
        this.access = access;
        this.clock = clock;
        this.notifications = notifications;
    }

    boolean canManage(UserDetailsImpl user) {
        return access.holds(user, UserPermission.PERMISSION_EVENT_MANAGE);
    }

    static boolean isOrganizer(ClubEvent event, UserDetailsImpl user) {
        return event.isActivity() && event.getOrganizers().stream().anyMatch(organizer -> MaintenanceAccess.isSameUser(organizer, user));
    }

    boolean canOrganize(ClubEvent event, UserDetailsImpl user) {
        return event.isActivity() && (canManage(user) || isOrganizer(event, user));
    }

    static void requireMeeting(ClubEvent event) {
        if (event.isActivity()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Not for activities");
        }
    }

    private static ClubEvent requireActivity(ClubEvent event) {
        if (!event.isActivity()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only for activities");
        }
        return event;
    }

    /** {@code 404} for an unknown event, {@code 409} for a meeting. */
    ClubEvent activity(String id) {
        return requireActivity(events.findById(id).orElseThrow(EventService::notFound));
    }

    /** Locked until the end of the transaction, so registrations change one after another and never exceed the maximum. */
    ClubEvent lockedActivity(String id) {
        return requireActivity(events.findForUpdate(id).orElseThrow(EventService::notFound));
    }

    /** Like {@link #activity}, {@code 403} for who does not organize it. */
    ClubEvent organized(String id, UserDetailsImpl user) {
        return requireOrganizer(activity(id), user);
    }

    ClubEvent lockedOrganized(String id, UserDetailsImpl user) {
        return requireOrganizer(lockedActivity(id), user);
    }

    private ClubEvent requireOrganizer(ClubEvent event, UserDetailsImpl user) {
        if (!canOrganize(event, user)) {
            throw new AccessDeniedException("Organizers only");
        }
        return event;
    }

    /** Of an activity by its dates: without an end it goes on until the first day is over. */
    EventStatus status(ClubEvent event) {
        if (!event.isActivity()) {
            return event.getStatus();
        }
        LocalDateTime now = clock.now();
        LocalDateTime end = event.getEndsAt() != null ? event.getEndsAt() : event.getStartsAt().toLocalDate().plusDays(1).atStartOfDay();
        return now.isBefore(event.getStartsAt()) ? EventStatus.PLANNED : now.isBefore(end) ? EventStatus.RUNNING : EventStatus.ENDED;
    }

    /** Whether members can answer, register or withdraw now. */
    boolean isRegistrationOpen(ClubEvent event) {
        LocalDate until = event.getRegistrationUntil();
        return event.getCancelledAt() == null && status(event) == EventStatus.PLANNED && (until == null || !clock.today().isAfter(until));
    }

    /** Somebody worked on it: it is kept longer and the reminders start from the beginning, see {@link EventReminders}. */
    void touch(ClubEvent event) {
        event.setLastActivityAt(Instant.now());
        if (event.getRemindedOn() != null) {
            event.setRemindedOn(null);
            notifications.eventReminderDone(event);
        }
    }
}

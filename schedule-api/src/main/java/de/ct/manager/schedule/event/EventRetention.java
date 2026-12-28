package de.ct.manager.schedule.event;

import java.time.LocalDate;

import org.springframework.stereotype.Component;

import de.ct.manager.schedule.notification.NotificationType;
import de.ct.manager.schedule.util.ClubClock;

/**
 * How long events are kept. The time counts from the end; for events that never took place from their date or the last
 * change, whatever is later, so a planned one does not disappear before. A running event is kept until somebody ends it and
 * an ended one until its final minutes were saved or waived: decisions are never lost without anybody having decided so.
 * Activities have a time of their own and are never started or ended, so for them it counts from the last day or the last
 * change (also of the board) and they need no minutes.
 */
@Component
class EventRetention {

    /** How long before the deletion the event administrators are told, and how often they are reminded. */
    static final int REMINDER_DAYS = 14;

    private final ClubClock clock;

    EventRetention(ClubClock clock) {
        this.clock = clock;
    }

    /** The last day the event is kept; {@code null}: it is not deleted by itself. */
    LocalDate lastDay(ClubEvent event, ClubEventSetting setting) {
        Integer days = event.isActivity() ? setting.getActivityRetentionDays() : setting.getRetentionDays();
        if (days == null || event.getStatus() == EventStatus.RUNNING) {
            return null;
        }
        return from(event).plusDays(days);
    }

    private LocalDate from(ClubEvent event) {
        if (event.getStatus() == EventStatus.ENDED) {
            return event.getEndedAt().atZone(clock.zone()).toLocalDate();
        }
        LocalDate planned = (event.getEndsAt() == null ? event.getStartsAt() : event.getEndsAt()).toLocalDate();
        LocalDate changed = event.getLastActivityAt().atZone(clock.zone()).toLocalDate();
        return changed.isAfter(planned) ? changed : planned;
    }

    private static boolean isSecured(ClubEvent event) {
        return event.getStatus() != EventStatus.ENDED || event.getProtocolSavedAt() != null || event.getProtocolWaivedAt() != null;
    }

    /**
     * What the event administrators have to be reminded of today, at most every {@value #REMINDER_DAYS} days; {@code null}: nothing.
     * Nobody is told that an event goes before it took place, also if it is only kept for some days. A running one is
     * forgotten from the day after its date and the last change, whatever the club chose for the deletion.
     */
    NotificationType reminder(ClubEvent event, ClubEventSetting setting) {
        LocalDate today = clock.today();
        if (!today.isAfter(from(event)) || (event.getRemindedOn() != null && today.isBefore(event.getRemindedOn().plusDays(REMINDER_DAYS)))) {
            return null;
        }
        if (event.getStatus() == EventStatus.RUNNING) {
            return NotificationType.EVENT_NOT_ENDED;
        }
        LocalDate lastDay = lastDay(event, setting);
        if (lastDay == null || today.isBefore(lastDay.minusDays(REMINDER_DAYS))) {
            return null;
        }
        return isSecured(event) ? NotificationType.EVENT_DELETION_DUE : NotificationType.EVENT_PROTOCOL_MISSING;
    }

    boolean isDue(ClubEvent event, ClubEventSetting setting) {
        LocalDate lastDay = lastDay(event, setting);
        return lastDay != null && isSecured(event) && clock.today().isAfter(lastDay);
    }
}

package de.ct.manager.schedule.event;

import java.time.LocalDate;

import org.springframework.stereotype.Component;

import de.ct.manager.schedule.util.ClubClock;

/**
 * How long events are kept. The time counts from the end; for events that never took place from their date or the last
 * change, whatever is later, so a planned one does not disappear before. A running event is kept until somebody ends it and
 * an ended one until its final minutes were saved or waived: decisions are never lost without anybody having decided so.
 */
@Component
class EventRetention {

    private final ClubClock clock;

    EventRetention(ClubClock clock) {
        this.clock = clock;
    }

    /** The last day the event is kept; {@code null}: it is not deleted by itself. */
    LocalDate lastDay(ClubEvent event, ClubEventSetting setting) {
        if (setting.getRetentionDays() == null || event.getStatus() == EventStatus.RUNNING) {
            return null;
        }
        return from(event).plusDays(setting.getRetentionDays());
    }

    private LocalDate from(ClubEvent event) {
        if (event.getStatus() == EventStatus.ENDED) {
            return event.getEndedAt().atZone(clock.zone()).toLocalDate();
        }
        LocalDate planned = (event.getEndsAt() == null ? event.getStartsAt() : event.getEndsAt()).toLocalDate();
        LocalDate changed = event.getLastActivityAt().atZone(clock.zone()).toLocalDate();
        return changed.isAfter(planned) ? changed : planned;
    }

    boolean isDue(ClubEvent event, ClubEventSetting setting) {
        LocalDate lastDay = lastDay(event, setting);
        boolean secured = event.getStatus() != EventStatus.ENDED || event.getProtocolSavedAt() != null || event.getProtocolWaivedAt() != null;
        return lastDay != null && secured && clock.today().isAfter(lastDay);
    }
}

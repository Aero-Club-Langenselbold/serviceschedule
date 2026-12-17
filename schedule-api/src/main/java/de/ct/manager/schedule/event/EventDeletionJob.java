package de.ct.manager.schedule.event;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import lombok.extern.slf4j.Slf4j;

/**
 * Deletes due events every night, also in clubs that switched the module off meanwhile, and reminds of the others ({@link EventReminders}). {@code schedule.event-deletion.cron}:
 * default 03:45, {@code -} switches the job off.
 */
@Component
@Slf4j
public class EventDeletionJob {

    private final EventDeletionService deletion;
    private final EventReminders reminders;
    private final Tenants tenants;

    public EventDeletionJob(EventDeletionService deletion, EventReminders reminders, Tenants tenants) {
        this.reminders = reminders;
        this.deletion = deletion;
        this.tenants = tenants;
    }

    @Scheduled(cron = "${schedule.event-deletion.cron:0 45 3 * * *}", zone = "${schedule.calendar.timezone:Europe/Berlin}")
    public void deleteDueEvents() {
        tenants.forEachActive("The deletion of events", () -> {
            int deleted = 0;
            for (String id : deletion.due()) {
                try {
                    deleted += deletion.delete(id) ? 1 : 0;
                } catch (RuntimeException e) {
                    log.error("The event {} could not be deleted", id, e);
                }
            }
            if (deleted > 0) {
                log.info("{} event(s) of the club {} deleted", deleted, TenantContext.current());
            }
            for (String id : reminders.due()) {
                try {
                    reminders.remind(id);
                } catch (RuntimeException e) {
                    log.error("Nobody could be reminded of the event {}", id, e);
                }
            }
        });
    }
}

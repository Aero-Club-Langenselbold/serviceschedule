package de.ct.manager.schedule.event;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.notification.NotificationType;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.ModuleAccess;
import de.ct.manager.schedule.util.ClubClock;

/**
 * Reminds the event administrators of events that are deleted soon, lack their minutes or were never ended, see
 * {@link EventRetention#reminder}. Called by {@link EventDeletionJob}.
 */
@Service
public class EventReminders {

    private final ClubEventRepository events;
    private final EventSettingsService settings;
    private final EventRetention retention;
    private final NotificationService notifications;
    private final ModuleAccess modules;
    private final ClubClock clock;

    EventReminders(ClubEventRepository events, EventSettingsService settings, EventRetention retention, NotificationService notifications, ModuleAccess modules,
            ClubClock clock) {
        this.events = events;
        this.settings = settings;
        this.retention = retention;
        this.notifications = notifications;
        this.modules = modules;
        this.clock = clock;
    }

    /** Of the current club; none without the module, nobody could open them. */
    @Transactional(readOnly = true)
    public List<String> due() {
        if (!modules.isActive(ClubModule.EVENTS)) {
            return List.of();
        }
        ClubEventSetting setting = settings.current();
        return events.findAll().stream().filter(event -> retention.reminder(event, setting) != null).map(ClubEvent::getId).toList();
    }

    /** In a transaction of its own and checked again: somebody may have taken care of the event meanwhile. */
    @Transactional
    public void remind(String id) {
        events.findForUpdate(id).ifPresent(event -> {
            NotificationType reminder = retention.reminder(event, settings.current());
            if (reminder != null) {
                notifications.remindOfEvent(event, reminder);
                event.setRemindedOn(clock.today());
            }
        });
    }
}

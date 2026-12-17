package de.ct.manager.schedule.event;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Deletes the events whose time is up, see {@link EventRetention}; everything that belongs to them goes with the row. */
@Service
public class EventDeletionService {

    private final ClubEventRepository events;
    private final EventSettingsService settings;
    private final EventRetention retention;
    private final EventChannels channels;

    EventDeletionService(ClubEventRepository events, EventSettingsService settings, EventRetention retention, EventChannels channels) {
        this.events = events;
        this.settings = settings;
        this.retention = retention;
        this.channels = channels;
    }

    @Transactional(readOnly = true)
    public List<String> due() {
        ClubEventSetting setting = settings.current();
        return events.findAll().stream().filter(event -> retention.isDue(event, setting)).map(ClubEvent::getId).toList();
    }

    /** In a transaction of its own and checked again: the event may have been changed meanwhile. */
    @Transactional
    public boolean delete(String id) {
        ClubEvent event = events.findForUpdate(id).filter(found -> retention.isDue(found, settings.current())).orElse(null);
        if (event == null) {
            return false;
        }
        events.delete(event);
        channels.changed(id);
        return true;
    }
}

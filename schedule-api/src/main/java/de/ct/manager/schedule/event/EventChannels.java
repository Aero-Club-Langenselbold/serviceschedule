package de.ct.manager.schedule.event;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import de.ct.manager.schedule.live.LiveChannels;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Live signals of an event, one channel for each kind of viewer, as only participants and event administrators may know how
 * many are present. {@value #CHANGED}: load the event anew. {@value #ATTENDANCE}: how many are present, so that a full
 * room joining does not make every device ask for it. {@value #POLLS}: load the polls anew. {@value #VOTED}: somebody voted,
 * only for event administrators and without saying where, as the answers show how many it were. {@value #TASKS}: the board of
 * an activity changed, only for who organizes it.
 */
@Component
public class EventChannels {

    static final String CHANGED = "event";
    static final String ATTENDANCE = "attendance";
    static final String POLLS = "polls";
    static final String VOTED = "voted";
    static final String TASKS = "tasks";

    enum Viewer {
        MEMBER, ATTENDEE, MANAGER,
        /** Of an activity: its organizers and the event administrators. */
        ORGANIZER
    }

    private final LiveChannels channels;

    public EventChannels(LiveChannels channels) {
        this.channels = channels;
    }

    private static String topic(String eventId, Viewer viewer) {
        return "event:" + eventId + ":" + viewer;
    }

    ResponseEntity<SseEmitter> open(String eventId, Viewer viewer, HttpServletRequest request) {
        return channels.open(topic(eventId, viewer), request);
    }

    void changed(String eventId) {
        for (Viewer viewer : Viewer.values()) {
            channels.sendAfterCommit(topic(eventId, viewer), CHANGED, "");
        }
    }

    void attendance(String eventId, int present) {
        for (Viewer viewer : new Viewer[] { Viewer.ATTENDEE, Viewer.MANAGER }) {
            channels.sendAfterCommit(topic(eventId, viewer), ATTENDANCE, String.valueOf(present));
        }
    }

    void tasks(String eventId) {
        channels.sendAfterCommit(topic(eventId, Viewer.ORGANIZER), TASKS, "");
    }

    void polls(String eventId) {
        channels.sendAfterCommit(topic(eventId, Viewer.ATTENDEE), POLLS, "");
        channels.sendAfterCommit(topic(eventId, Viewer.MANAGER), POLLS, "");
    }

    /** Nothing participants need to know. */
    void drafts(String eventId) {
        channels.sendAfterCommit(topic(eventId, Viewer.MANAGER), POLLS, "");
    }

    void voted(String eventId) {
        channels.sendAfterCommit(topic(eventId, Viewer.MANAGER), VOTED, "");
    }
}

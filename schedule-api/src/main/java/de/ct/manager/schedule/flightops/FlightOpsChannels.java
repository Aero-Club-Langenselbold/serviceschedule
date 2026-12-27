package de.ct.manager.schedule.flightops;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import de.ct.manager.schedule.live.LiveChannels;
import jakarta.servlet.http.HttpServletRequest;

/** Live signal of the flight operations: {@value #CHANGED} = load the day anew (several devices, the winch book). */
@Component
public class FlightOpsChannels {

    static final String TOPIC = "flight-ops";
    static final String CHANGED = "changed";

    private final LiveChannels channels;

    public FlightOpsChannels(LiveChannels channels) {
        this.channels = channels;
    }

    ResponseEntity<SseEmitter> open(HttpServletRequest request) {
        return channels.open(TOPIC, request);
    }

    public void changed() {
        channels.sendAfterCommit(TOPIC, CHANGED, "");
    }
}

package de.ct.manager.schedule.event;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.event.EventDtos.EventDetail;
import de.ct.manager.schedule.event.EventDtos.EventRequest;
import de.ct.manager.schedule.event.EventDtos.EventSettings;
import de.ct.manager.schedule.event.EventDtos.EventSettingsRequest;
import de.ct.manager.schedule.event.EventDtos.EventSummary;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.validation.Valid;

/** Events of the club: every member reads the published ones, event administrators manage all. Kiosk sessions do not get here. */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/events")
@RequiresModule(ClubModule.EVENTS)
@PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
public class EventController {

    private final EventService events;
    private final EventSettingsService settings;

    public EventController(EventService events, EventSettingsService settings) {
        this.events = events;
        this.settings = settings;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
    public List<EventSummary> list(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return events.list(currentUser);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
    public EventDetail get(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return events.get(id, currentUser);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EventDetail create(@Valid @RequestBody EventRequest request) {
        return events.create(request);
    }

    @PutMapping("/{id}")
    public EventDetail update(@PathVariable String id, @Valid @RequestBody EventRequest request) {
        return events.update(id, request);
    }

    @PostMapping("/{id}/publish")
    public EventDetail publish(@PathVariable String id) {
        return events.publish(id);
    }

    @PostMapping("/{id}/start")
    public EventDetail start(@PathVariable String id) {
        return events.start(id);
    }

    @PostMapping("/{id}/end")
    public EventDetail end(@PathVariable String id) {
        return events.end(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        events.delete(id);
    }

    @GetMapping("/settings")
    public EventSettings settings() {
        return settings.get();
    }

    @PutMapping("/settings")
    public EventSettings saveSettings(@Valid @RequestBody EventSettingsRequest request) {
        return settings.save(request);
    }
}

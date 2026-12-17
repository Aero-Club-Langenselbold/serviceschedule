package de.ct.manager.schedule.event;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import de.ct.manager.schedule.event.EventDtos.Attendance;
import de.ct.manager.schedule.event.EventDtos.AttendeeRequest;
import de.ct.manager.schedule.event.EventDtos.Candidate;
import de.ct.manager.schedule.event.EventDtos.EventDetail;
import de.ct.manager.schedule.event.EventDtos.EventRequest;
import de.ct.manager.schedule.event.EventDtos.EventSettings;
import de.ct.manager.schedule.event.EventDtos.EventSettingsRequest;
import de.ct.manager.schedule.event.EventDtos.EventSummary;
import de.ct.manager.schedule.event.EventDtos.JoinInfo;
import de.ct.manager.schedule.event.EventDtos.JoinRequest;
import de.ct.manager.schedule.event.EventDtos.LeftRequest;
import de.ct.manager.schedule.event.EventDtos.YouthRepresentativeRequest;
import de.ct.manager.schedule.security.AuthTokenFilter;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.servlet.http.HttpServletRequest;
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
    private final AttendanceService attendance;
    private final EventChannels channels;
    private final JwtUtils jwtUtils;

    public EventController(EventService events, EventSettingsService settings, AttendanceService attendance, EventChannels channels, JwtUtils jwtUtils) {
        this.attendance = attendance;
        this.channels = channels;
        this.jwtUtils = jwtUtils;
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
    public EventDetail create(@Valid @RequestBody EventRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return events.create(request, currentUser);
    }

    @PutMapping("/{id}")
    public EventDetail update(@PathVariable String id, @Valid @RequestBody EventRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return events.update(id, request, currentUser);
    }

    @PostMapping("/{id}/publish")
    public EventDetail publish(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return events.publish(id, currentUser);
    }

    @PostMapping("/{id}/start")
    public EventDetail start(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return events.start(id, currentUser);
    }

    @PostMapping("/{id}/end")
    public EventDetail end(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return events.end(id, currentUser);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        events.delete(id);
    }

    @PostMapping("/{id}/code")
    public EventDetail renewCode(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return events.renewCode(id, currentUser);
    }

    // --- taking part

    @GetMapping("/join")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
    public JoinInfo joinInfo() {
        return new JoinInfo(settings.current().getPrivacyUrl());
    }

    @PostMapping("/join")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
    public EventDetail join(@Valid @RequestBody JoinRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        requireOwnSession(http);
        return attendance.join(request.code(), currentUser);
    }

    @PostMapping("/{id}/join")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
    public EventDetail joinFromList(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        requireOwnSession(http);
        return attendance.joinFromList(id, currentUser);
    }

    @PostMapping("/{id}/leave")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
    public EventDetail leave(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        requireOwnSession(http);
        return attendance.leave(id, currentUser);
    }

    /** Taking part and voting is personal (§ 38 BGB): nobody does it working as somebody else or as the club. */
    private void requireOwnSession(HttpServletRequest http) {
        String token = AuthTokenFilter.parseJwt(http);
        if (jwtUtils.getImpersonatorFromJwtToken(token) != null || jwtUtils.getClubWork(token) != null) {
            throw new AccessDeniedException("Not while working as another user");
        }
    }

    /** Signals without content, see {@link EventChannels}. */
    @GetMapping("/{id}/stream")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
    public ResponseEntity<SseEmitter> stream(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        return channels.open(id, events.viewer(id, currentUser), http);
    }

    // --- attendance

    @GetMapping("/{id}/attendees")
    public Attendance attendees(@PathVariable String id) {
        return attendance.list(id);
    }

    @GetMapping("/{id}/candidates")
    public List<Candidate> candidates(@PathVariable String id, @RequestParam(defaultValue = "") String search) {
        return attendance.candidates(id, search);
    }

    @PostMapping("/{id}/attendees")
    public Attendance addAttendee(@PathVariable String id, @Valid @RequestBody AttendeeRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return attendance.add(id, request.participantId(), currentUser);
    }

    @PutMapping("/{id}/attendees/{attendeeId}/left")
    public Attendance setLeft(@PathVariable String id, @PathVariable String attendeeId, @Valid @RequestBody LeftRequest request) {
        return attendance.setLeft(id, attendeeId, request.left());
    }

    @PostMapping("/{id}/attendees/recheck")
    public Attendance recheck(@PathVariable String id) {
        return attendance.recheck(id);
    }

    @PutMapping("/{id}/youth-representative")
    public Attendance setYouthRepresentative(@PathVariable String id, @Valid @RequestBody YouthRepresentativeRequest request) {
        return attendance.setYouthRepresentative(id, request.participantId());
    }

    // --- settings

    @GetMapping("/settings")
    public EventSettings settings() {
        return settings.get();
    }

    @PutMapping("/settings")
    public EventSettings saveSettings(@Valid @RequestBody EventSettingsRequest request) {
        return settings.save(request);
    }
}

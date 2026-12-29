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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.event.EventDtos.AnswerRequest;
import de.ct.manager.schedule.event.EventDtos.Candidate;
import de.ct.manager.schedule.event.EventDtos.EventDetail;
import de.ct.manager.schedule.event.EventDtos.EventTypeRef;
import de.ct.manager.schedule.event.EventDtos.EventTypesRequest;
import de.ct.manager.schedule.event.EventDtos.InvitationRequest;
import de.ct.manager.schedule.event.EventDtos.InvitationResponse;
import de.ct.manager.schedule.event.EventDtos.OrganizersRequest;
import de.ct.manager.schedule.event.EventDtos.RegistrationRequest;
import de.ct.manager.schedule.event.EventDtos.RegistrationResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.security.OwnSession;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * What only activities have: cancelling, organizers and registrations. Every member gets here; who organizes the activity is
 * decided for each one by the services ({@link EventAccess}), a meeting answers {@code 409}.
 */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/events")
@RequiresModule(ClubModule.EVENTS)
@PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
public class ActivityController {

    private final ActivityService activities;
    private final RegistrationService registrations;
    private final EventTypeService types;
    private final OwnSession ownSession;

    ActivityController(ActivityService activities, RegistrationService registrations, EventTypeService types, OwnSession ownSession) {
        this.activities = activities;
        this.registrations = registrations;
        this.types = types;
        this.ownSession = ownSession;
    }

    // --- types

    @GetMapping("/types")
    public List<EventTypeRef> types() {
        return types.list();
    }

    @PutMapping("/types")
    @PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
    public List<EventTypeRef> saveTypes(@Valid @RequestBody EventTypesRequest request) {
        return types.replace(request.types());
    }

    // --- organizers

    @PostMapping("/{id}/cancel")
    public EventDetail cancel(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return activities.cancel(id, currentUser);
    }

    @GetMapping("/{id}/organizer-candidates")
    @PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
    public List<Person> organizerCandidates(@PathVariable String id) {
        return activities.organizerCandidates(id);
    }

    @PutMapping("/{id}/organizers")
    @PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
    public EventDetail setOrganizers(@PathVariable String id, @Valid @RequestBody OrganizersRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return activities.setOrganizers(id, request.userIds(), currentUser);
    }

    // --- registrations

    @GetMapping("/{id}/registrations")
    public List<RegistrationResponse> registrations(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return registrations.list(id, currentUser);
    }

    @PutMapping("/{id}/registrations/me")
    public EventDetail answer(@PathVariable String id, @Valid @RequestBody AnswerRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        ownSession.require(http);
        return registrations.answer(id, request, currentUser);
    }

    @DeleteMapping("/{id}/registrations/me")
    public EventDetail withdraw(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        ownSession.require(http);
        return registrations.withdraw(id, currentUser);
    }

    /** Members by name, to invite or add them. */
    @GetMapping("/{id}/members")
    public List<Candidate> members(@PathVariable String id, @RequestParam(defaultValue = "") String search, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return activities.members(id, search, currentUser);
    }

    @PostMapping("/{id}/invitations")
    public InvitationResponse invite(@PathVariable String id, @Valid @RequestBody InvitationRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return registrations.invite(id, request, currentUser);
    }

    @PostMapping("/{id}/registrations")
    public List<RegistrationResponse> add(@PathVariable String id, @Valid @RequestBody RegistrationRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return registrations.add(id, request, currentUser);
    }

    @PutMapping("/{id}/registrations/{registrationId}")
    public List<RegistrationResponse> correct(@PathVariable String id, @PathVariable String registrationId, @Valid @RequestBody AnswerRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return registrations.correct(id, registrationId, request, currentUser);
    }

    @DeleteMapping("/{id}/registrations/{registrationId}")
    public List<RegistrationResponse> remove(@PathVariable String id, @PathVariable String registrationId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return registrations.remove(id, registrationId, currentUser);
    }
}

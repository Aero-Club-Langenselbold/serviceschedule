package de.ct.manager.schedule.event;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.event.EventDtos.AnswerRequest;
import de.ct.manager.schedule.event.EventDtos.EventDetail;
import de.ct.manager.schedule.event.EventDtos.InvitationRequest;
import de.ct.manager.schedule.event.EventDtos.InvitationResponse;
import de.ct.manager.schedule.event.EventDtos.RegistrationRequest;
import de.ct.manager.schedule.event.EventDtos.RegistrationResponse;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.participant.MemberStatus;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;

/**
 * Who is invited to an activity and who comes. Every change locks the event first: two acceptances at the same time never
 * take the last place twice. Members answer until the registration closes, organizers correct afterwards too; nothing
 * changes once the activity is cancelled.
 */
@Service
public class RegistrationService {

    private final EventAccess access;
    private final EventService events;
    private final ActivityViews views;
    private final EventChannels channels;
    private final ClubEventRegistrationRepository registrations;
    private final ParticipantRepository participants;
    private final UserRepository users;
    private final MaintenanceAccess maintenanceAccess;
    private final NotificationService notifications;

    RegistrationService(EventAccess access, EventService events, ActivityViews views, EventChannels channels, ClubEventRegistrationRepository registrations,
            ParticipantRepository participants, UserRepository users, MaintenanceAccess maintenanceAccess, NotificationService notifications) {
        this.access = access;
        this.events = events;
        this.views = views;
        this.channels = channels;
        this.registrations = registrations;
        this.participants = participants;
        this.users = users;
        this.maintenanceAccess = maintenanceAccess;
        this.notifications = notifications;
    }

    // --- members

    /** Organizers see everybody, members who (perhaps) come only the others who do, everybody else nobody ({@code 403}). */
    @Transactional(readOnly = true)
    public List<RegistrationResponse> list(String id, UserDetailsImpl user) {
        ClubEvent event = access.activity(id);
        boolean organizes = access.canOrganize(event, user);
        if (!ActivityViews.seesNames(organizes, views.own(event, user).orElse(null))) {
            throw new AccessDeniedException("Only for who takes part");
        }
        Set<String> reachable = organizes ? addressesOfSignedIn() : Set.of();
        return registrations.findByEventId(id).stream().filter(registration -> organizes || registration.getStatus().isComing())
                .sorted(Comparator.comparing((ClubEventRegistration registration) -> registration.getParticipant().getFullname(), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(ClubEventRegistration::getId))
                .map(registration -> new RegistrationResponse(registration.getId(), registration.getParticipant().getFullname(), registration.getStatus(), registration.getCompanions(),
                        organizes ? registration.getInvitedAt() != null : null, organizes ? registration.getAnsweredAt() : null,
                        organizes ? isReachable(registration.getParticipant(), reachable) : null)).toList();
    }

    /** Answers the invitation or, where members may register by themselves, registers. */
    @Transactional
    public EventDetail answer(String id, AnswerRequest request, UserDetailsImpl user) {
        ClubEvent event = access.lockedActivity(id);
        Participant member = self(user);
        requireAnswer(request.status());
        requireOpen(event);
        ClubEventRegistration registration = registrations.findByEventIdAndParticipantId(id, member.getId()).orElse(null);
        if (registration == null || registration.getInvitedAt() == null) {
            if (registration == null && !event.isSelfRegistration()) {
                throw new AccessDeniedException("Not invited");
            }
            if (!request.status().isComing()) {
                throw badRequest("Who was not invited withdraws the registration");
            }
        }
        if (registration == null) {
            registration = create(event, member);
        }
        answer(event, registration, request.status(), request.companions());
        return changed(event, user);
    }

    /** Only a registration of one's own; an invitation is declined instead ({@code 409}). */
    @Transactional
    public EventDetail withdraw(String id, UserDetailsImpl user) {
        ClubEvent event = access.lockedActivity(id);
        ClubEventRegistration registration = registrations.findByEventIdAndParticipantId(id, self(user).getId()).orElseThrow(RegistrationService::notFound);
        requireOpen(event);
        if (registration.getInvitedAt() != null) {
            throw conflict("An invitation is declined");
        }
        registrations.delete(registration);
        registrations.flush();
        return changed(event, user);
    }

    /** The member of the account; whoever is not in the member list can organize but not take part. */
    private Participant self(UserDetailsImpl user) {
        return participants.findFirstByEmailIgnoreCase(user.getUsername()).orElseThrow(() -> new AccessDeniedException("Not in the member list"));
    }

    private void requireOpen(ClubEvent event) {
        if (!access.isRegistrationOpen(event)) {
            throw conflict("The registration is closed");
        }
    }

    // --- organizers

    /** Who is on the list already keeps the answer and gets no second message. */
    @Transactional
    public InvitationResponse invite(String id, InvitationRequest request, UserDetailsImpl user) {
        ClubEvent event = changeable(id, user);
        Set<String> ids = request.participantIds() == null ? Set.of() : request.participantIds();
        Set<String> statuses = request.memberStatuses() == null ? Set.of() : request.memberStatuses().stream().map(MemberStatus::key).collect(Collectors.toSet());
        if (ids.isEmpty() && statuses.isEmpty() && !request.everybody()) {
            throw badRequest("Nobody chosen");
        }
        Map<String, Participant> members = participants.findAll().stream().collect(Collectors.toMap(Participant::getId, Function.identity()));
        if (!members.keySet().containsAll(ids)) {
            throw badRequest("Unknown member");
        }
        Set<String> registered = registrations.findByEventId(id).stream().map(registration -> registration.getParticipant().getId()).collect(Collectors.toSet());
        List<Participant> invited = members.values().stream().filter(member -> !registered.contains(member.getId()))
                .filter(member -> request.everybody() || ids.contains(member.getId())
                        || (member.getMemberStatus() != null && statuses.contains(MemberStatus.key(member.getMemberStatus())))).toList();
        invited.forEach(member -> {
            ClubEventRegistration registration = create(event, member);
            registration.setInvitedAt(Instant.now());
            registrations.save(registration);
        });
        if (!invited.isEmpty()) {
            notifyInvited(event, invited, user);
            changed(event, user);
        }
        Set<String> reachable = addressesOfSignedIn();
        return new InvitationResponse(invited.size(), (int) invited.stream().filter(member -> !isReachable(member, reachable)).count());
    }

    /** Counts as accepted, e.g. for members without a device; {@code 409} if the member is on the list already. */
    @Transactional
    public List<RegistrationResponse> add(String id, RegistrationRequest request, UserDetailsImpl user) {
        ClubEvent event = changeable(id, user);
        Participant member = participants.findById(request.participantId()).orElseThrow(() -> badRequest("Unknown member"));
        if (registrations.findByEventIdAndParticipantId(id, member.getId()).isPresent()) {
            throw conflict("The member is on the list already");
        }
        ClubEventRegistration registration = create(event, member);
        registration.setInvitedAt(Instant.now());
        answer(event, registration, RegistrationStatus.ACCEPTED, request.companions());
        notifyInvited(event, List.of(member), user);
        changed(event, user);
        return list(id, user);
    }

    @Transactional
    public List<RegistrationResponse> correct(String id, String registrationId, AnswerRequest request, UserDetailsImpl user) {
        ClubEvent event = changeable(id, user);
        ClubEventRegistration registration = registrations.findByIdAndEventId(registrationId, id).orElseThrow(RegistrationService::notFound);
        requireAnswer(request.status());
        answer(event, registration, request.status(), request.companions());
        changed(event, user);
        return list(id, user);
    }

    @Transactional
    public List<RegistrationResponse> remove(String id, String registrationId, UserDetailsImpl user) {
        ClubEvent event = changeable(id, user);
        ClubEventRegistration registration = registrations.findByIdAndEventId(registrationId, id).orElseThrow(RegistrationService::notFound);
        notifications.eventInvitationWithdrawn(event, registration.getParticipant().getEmail());
        registrations.delete(registration);
        registrations.flush();
        changed(event, user);
        return list(id, user);
    }

    private ClubEvent changeable(String id, UserDetailsImpl user) {
        ClubEvent event = access.lockedOrganized(id, user);
        if (event.getCancelledAt() != null) {
            throw conflict("The activity is cancelled");
        }
        return event;
    }

    private void notifyInvited(ClubEvent event, Collection<Participant> members, UserDetailsImpl user) {
        notifications.eventInvited(event, members.stream().map(Participant::getEmail).toList(), maintenanceAccess.currentUser(user));
    }

    // --- shared

    private static ClubEventRegistration create(ClubEvent event, Participant member) {
        ClubEventRegistration registration = new ClubEventRegistration();
        registration.setEvent(event);
        registration.setParticipant(member);
        return registration;
    }

    /** {@code 409} if it takes more places than are left; giving some back is always possible, also if the maximum was lowered. */
    private void answer(ClubEvent event, ClubEventRegistration registration, RegistrationStatus status, int companions) {
        int before = registration.places();
        registration.answer(status, companions);
        if (event.getMaxParticipants() != null && registration.places() > before) {
            int others = registrations.findByEventId(event.getId()).stream().filter(other -> !other.getId().equals(registration.getId())).mapToInt(ClubEventRegistration::places).sum();
            if (others + registration.places() > event.getMaxParticipants()) {
                throw conflict("Not enough places left");
            }
        }
        registrations.saveAndFlush(registration);
    }

    private EventDetail changed(ClubEvent event, UserDetailsImpl user) {
        access.touch(event);
        channels.changed(event.getId());
        return events.detail(event, user);
    }

    private static void requireAnswer(RegistrationStatus status) {
        if (status == RegistrationStatus.INVITED) {
            throw badRequest("No answer");
        }
    }

    private Set<String> addressesOfSignedIn() {
        return users.findSignedInMembers().stream().map(user -> user.getUsername().toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
    }

    private static boolean isReachable(Participant member, Set<String> addresses) {
        return member.getEmail() != null && addresses.contains(member.getEmail().toLowerCase(Locale.ROOT));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Registration not found");
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}

package de.ct.manager.schedule.event;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.event.EventDtos.EventDetail;
import de.ct.manager.schedule.event.EventDtos.EventManagement;
import de.ct.manager.schedule.event.EventDtos.EventRequest;
import de.ct.manager.schedule.event.EventDtos.EventSummary;
import de.ct.manager.schedule.event.EventDtos.Participation;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.UserDetailsImpl;

/**
 * The events of the club. Members see name, time and place of every one, participants also what belongs to the
 * meeting ({@link Participation}); event administrators manage them. An event is PLANNED once saved and goes on to RUNNING → ENDED; once ended it only can be deleted.
 * Activities share the list and the details with them, see {@link EventKind}; what only they have is in {@link ActivityService},
 * {@link RegistrationService} and {@link EventTaskService}.
 */
@Service
public class EventService {

    private final ClubEventRepository repository;
    private final EventSettingsService settings;
    private final ParticipantRepository participants;
    private final MaintenanceAccess access;
    private final ClubEventAttendeeRepository attendees;
    private final EventChannels channels;
    private final PollClosing polls;
    private final EventRetention retention;
    private final NotificationService notifications;
    private final EventAccess eventAccess;
    private final ActivityViews activities;
    private final EventTypeService types;
    private final ClubEventRegistrationRepository registrations;

    public EventService(ClubEventRepository repository, EventSettingsService settings, ParticipantRepository participants, MaintenanceAccess access,
            ClubEventAttendeeRepository attendees, EventChannels channels, PollClosing polls, EventRetention retention,
            NotificationService notifications, EventAccess eventAccess, ActivityViews activities, EventTypeService types, ClubEventRegistrationRepository registrations) {
        this.eventAccess = eventAccess;
        this.activities = activities;
        this.types = types;
        this.registrations = registrations;
        this.notifications = notifications;
        this.retention = retention;
        this.polls = polls;
        this.attendees = attendees;
        this.channels = channels;
        this.repository = repository;
        this.settings = settings;
        this.participants = participants;
        this.access = access;
    }

    boolean canManage(UserDetailsImpl user) {
        return eventAccess.canManage(user);
    }

    static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found");
    }

    private ClubEvent event(String id) {
        return repository.findById(id).orElseThrow(EventService::notFound);
    }

    @Transactional(readOnly = true)
    public List<EventSummary> list(UserDetailsImpl user) {
        Map<String, RegistrationStatus> own = participants.findFirstByEmailIgnoreCase(user.getUsername())
                .map(member -> registrations.findByParticipantId(member.getId()).stream()
                        .collect(Collectors.toMap(registration -> registration.getEvent().getId(), ClubEventRegistration::getStatus))).orElse(Map.of());
        Set<String> organized = repository.findByOrganizer(user.getId()).stream().map(ClubEvent::getId).collect(Collectors.toSet());
        return repository.findAllByOrderByStartsAtAscNameAsc().stream()
                .map(event -> new EventSummary(event.getId(), event.getKind(), event.getName(), event.getStartsAt(), event.getEndsAt(), event.getLocation(), eventAccess.status(event),
                        ActivityViews.type(event), event.getCancelledAt() != null, own.get(event.getId()), organized.contains(event.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public EventDetail get(String id, UserDetailsImpl user) {
        return detail(event(id), user);
    }

    /** Which live channel somebody gets. */
    @Transactional(readOnly = true)
    public EventChannels.Viewer viewer(String id, UserDetailsImpl user) {
        ClubEvent event = event(id);
        if (event.isActivity()) {
            return eventAccess.canOrganize(event, user) ? EventChannels.Viewer.ORGANIZER : EventChannels.Viewer.MEMBER;
        }
        return canManage(user) ? EventChannels.Viewer.MANAGER : attendee(event, user).isPresent() ? EventChannels.Viewer.ATTENDEE : EventChannels.Viewer.MEMBER;
    }

    Optional<ClubEventAttendee> attendee(ClubEvent event, UserDetailsImpl user) {
        return participants.findFirstByEmailIgnoreCase(user.getUsername()).flatMap(member -> attendees.findByEventIdAndParticipantId(event.getId(), member.getId()));
    }

    EventDetail detail(ClubEvent event, UserDetailsImpl user) {
        ClubEventSetting setting = settings.current();
        if (event.isActivity()) {
            return new EventDetail(event.getId(), event.getKind(), event.getName(), event.getStartsAt(), event.getEndsAt(), event.getLocation(), eventAccess.status(event), false,
                    null, null, activities.detail(event, setting, user));
        }
        return new EventDetail(event.getId(), event.getKind(), event.getName(), event.getStartsAt(), event.getEndsAt(), event.getLocation(), event.getStatus(),
                event.getJoinMode() == JoinMode.LIST, attendee(event, user).map(attendee -> participation(event, attendee, setting)).orElse(null),
                canManage(user) ? management(event, setting) : null, null);
    }

    private Participation participation(ClubEvent event, ClubEventAttendee attendee, ClubEventSetting setting) {
        boolean together = new VotingRights(setting).youthVotesTogether();
        Participant representative = together ? event.getYouthRepresentative() : null;
        return new Participation(attendee.getJoinedAt(), attendee.getLeftAt(), event.getDescription(), attendees.countByEventIdAndLeftAtIsNull(event.getId()),
                attendee.getVotingReason(), attendee.getEligibleFrom(), setting.getYouthVote(), representative == null ? null : representative.getFullname(),
                attendee.isOf(representative));
    }

    private EventManagement management(ClubEvent event, ClubEventSetting setting) {
        int votes = event.getFinalVotes() != null ? event.getFinalVotes() : votes(event, setting);
        return new EventManagement(event.getVersion(), event.getDescription(), event.getJoinMode(), event.getJoinCode(), event.getQuorumType(), event.getQuorumValue(), votes, quorum(event, votes),
                event.getChairperson(), event.getMinuteTaker(), event.getConvocation(), event.isDulyConvened(), event.isAgendaAnnounced(), event.getProceedings(),
                event.getStartedAt(), event.getEndedAt(), setting.getVotingStatuses().isEmpty(), setting.getPrivacyUrl() == null,
                event.getProtocolSavedAt(), event.getProtocolWaivedAt(), retention.lastDay(event, setting));
    }

    private int votes(ClubEvent event, ClubEventSetting setting) {
        return new VotingRights(setting).votes(participants.findAll(), event.getStartsAt().toLocalDate());
    }

    /** How many votes have to be present; percentages are rounded up. */
    static Integer quorum(ClubEvent event, int votes) {
        if (event.getFinalVotes() != null) {
            return event.getFinalQuorum();
        }
        if (event.getQuorumType() == null) {
            return null;
        }
        return event.getQuorumType() == QuorumType.COUNT ? event.getQuorumValue() : Math.ceilDiv(votes * event.getQuorumValue(), 100);
    }

    @Transactional
    public EventDetail create(EventRequest request, UserDetailsImpl user) {
        ClubEvent event = new ClubEvent();
        event.setKind(request.kind() == null ? EventKind.MEETING : request.kind());
        apply(event, request);
        if (event.isActivity()) {
            // nobody is told: members are invited
            return detail(repository.saveAndFlush(event), user);
        }
        event.setJoinCode(newCode());
        EventDetail detail = detail(repository.saveAndFlush(event), user);
        // members see it at once: there are no drafts
        notifications.eventPublished(event, access.currentUser(user));
        return detail;
    }

    /** Meetings by event administrators, activities also by their organizers, whatever their status. */
    @Transactional
    public EventDetail update(String id, EventRequest request, UserDetailsImpl user) {
        ClubEvent event = event(id);
        if (!canManage(user) && !eventAccess.canOrganize(event, user)) {
            throw new AccessDeniedException("Event administrators and organizers only");
        }
        if (request.kind() != null && request.kind() != event.getKind()) {
            throw badRequest("The kind of an event can not be changed");
        }
        if (!Objects.equals(event.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(ClubEvent.class, id);
        }
        if (event.getStatus() == EventStatus.ENDED) {
            throw conflict("The event has ended");
        }
        apply(event, request);
        remindAnew(event);
        return save(event, user);
    }

    private void apply(ClubEvent event, EventRequest request) {
        if (request.endsAt() != null && !request.endsAt().isAfter(request.startsAt())) {
            throw badRequest("The event has to end after its start");
        }
        if ((request.quorumType() == null) != (request.quorumValue() == null) || (request.quorumType() == QuorumType.PERCENT && request.quorumValue() > 100)) {
            throw badRequest("Invalid quorum");
        }
        if (event.isActivity()) {
            applyActivity(event, request);
        } else if (request.typeId() != null || request.selfRegistration() || request.registrationUntil() != null || request.maxParticipants() != null) {
            throw badRequest("Only for activities");
        }
        event.setName(request.name().strip());
        event.setDescription(blankToNull(request.description()));
        event.setStartsAt(request.startsAt());
        event.setEndsAt(request.endsAt());
        event.setLocation(blankToNull(request.location()));
        event.setJoinMode(request.joinMode() == null ? JoinMode.CODE : request.joinMode());
        event.setQuorumType(request.quorumType());
        event.setQuorumValue(request.quorumValue());
        event.setChairperson(blankToNull(request.chairperson()));
        event.setMinuteTaker(blankToNull(request.minuteTaker()));
        event.setConvocation(blankToNull(request.convocation()));
        event.setDulyConvened(request.dulyConvened());
        event.setAgendaAnnounced(request.agendaAnnounced());
        event.setProceedings(blankToNull(request.proceedings()));
    }

    private void applyActivity(ClubEvent event, EventRequest request) {
        if (request.quorumType() != null || Stream.of(request.chairperson(), request.minuteTaker(), request.convocation(), request.proceedings()).anyMatch(text -> blankToNull(text) != null)
                || request.dulyConvened() || request.agendaAnnounced()) {
            throw badRequest("Only for meetings");
        }
        if (request.registrationUntil() != null && request.registrationUntil().isAfter(request.startsAt().toLocalDate())) {
            throw badRequest("The registration has to close before the start");
        }
        event.setType(types.resolve(request.typeId()));
        event.setSelfRegistration(request.selfRegistration());
        event.setRegistrationUntil(request.registrationUntil());
        event.setMaxParticipants(request.maxParticipants());
    }

    /** Members can join from now on. */
    @Transactional
    public EventDetail start(String id, UserDetailsImpl user) {
        ClubEvent event = step(id, EventStatus.PLANNED, EventStatus.RUNNING);
        event.setStartedAt(Instant.now());
        if (event.getJoinCode() == null) {
            event.setJoinCode(newCode()); // created before there were codes
        }
        return save(event, user);
    }

    /** Closes open polls. {@code 409} while a result lacks the votes outside of the application. */
    @Transactional
    public EventDetail end(String id, UserDetailsImpl user) {
        repository.findForUpdate(id).orElseThrow(EventService::notFound);
        ClubEvent event = step(id, EventStatus.RUNNING, EventStatus.ENDED);
        if (!polls.closeAll(id)) {
            throw conflict("A result lacks the votes outside of the application");
        }
        int votes = votes(event, settings.current());
        event.setFinalQuorum(quorum(event, votes));
        event.setFinalVotes(votes);
        event.setEndedAt(Instant.now());
        event.setJoinCode(null);
        notifications.eventEnded(event);
        return save(event, user);
    }

    /** The former code and QR code no longer work; who joined with them stays. */
    @Transactional
    public EventDetail renewCode(String id, UserDetailsImpl user) {
        ClubEvent event = event(id);
        EventAccess.requireMeeting(event);
        if (event.getStatus() == EventStatus.ENDED) {
            throw conflict("The event has ended");
        }
        event.setJoinCode(newCode());
        return save(event, user);
    }

    private String newCode() {
        String code = JoinCode.create();
        return repository.findIdByJoinCode(code).isEmpty() ? code : newCode();
    }

    private ClubEvent step(String id, EventStatus from, EventStatus to) {
        ClubEvent event = event(id);
        EventAccess.requireMeeting(event);
        if (event.getStatus() != from) {
            throw conflict("The event is " + event.getStatus());
        }
        event.setStatus(to);
        remindAnew(event);
        return event;
    }

    /** Somebody took care of it: the reminders start from the beginning, see {@link EventReminders}. */
    private void remindAnew(ClubEvent event) {
        event.setRemindedOn(null);
        notifications.eventReminderDone(event);
    }

    EventDetail save(ClubEvent event, UserDetailsImpl user) {
        event.setLastActivityAt(Instant.now());
        repository.saveAndFlush(event);
        channels.changed(event.getId());
        return detail(event, user);
    }

    /** Reported by the page once it has the file, so a download that failed does not count. From now on the event may be deleted by itself. */
    @Transactional
    public EventDetail protocolSaved(String id, UserDetailsImpl user) {
        ClubEvent event = ended(id);
        if (event.getProtocolSavedAt() == null) {
            event.setProtocolSavedAt(Instant.now());
            remindAnew(event);
        }
        return save(event, user);
    }

    /** The club does without minutes of the application; they can still be downloaded until the event is deleted. */
    @Transactional
    public EventDetail waiveProtocol(String id, UserDetailsImpl user) {
        ClubEvent event = ended(id);
        if (event.getProtocolSavedAt() == null && event.getProtocolWaivedAt() == null) {
            event.setProtocolWaivedAt(Instant.now());
            remindAnew(event);
        }
        return save(event, user);
    }

    private ClubEvent ended(String id) {
        ClubEvent event = event(id);
        EventAccess.requireMeeting(event);
        if (event.getStatus() != EventStatus.ENDED) {
            throw conflict("The event has not ended");
        }
        return event;
    }

    /** A running event has to be ended first (an activity to be over or cancelled), so nobody loses it in the middle of it. */
    @Transactional
    public void delete(String id) {
        ClubEvent event = event(id);
        if (eventAccess.status(event) == EventStatus.RUNNING && event.getCancelledAt() == null) {
            throw conflict("The event is running");
        }
        repository.delete(event);
        channels.changed(id);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}

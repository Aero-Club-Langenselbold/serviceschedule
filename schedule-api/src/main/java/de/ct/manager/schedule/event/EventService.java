package de.ct.manager.schedule.event;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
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
import de.ct.manager.schedule.user.UserPermission;

/**
 * The events of the club. Members see name, time and place of the published ones, participants also what belongs to the
 * meeting ({@link Participation}); event administrators manage all of them. An event goes DRAFT → PLANNED → RUNNING → ENDED; once ended it only can be deleted.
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

    public EventService(ClubEventRepository repository, EventSettingsService settings, ParticipantRepository participants, MaintenanceAccess access,
            ClubEventAttendeeRepository attendees, EventChannels channels, PollClosing polls, EventRetention retention,
            NotificationService notifications) {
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
        return access.holds(user, UserPermission.PERMISSION_EVENT_MANAGE);
    }

    static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found");
    }

    private ClubEvent event(String id) {
        return repository.findById(id).orElseThrow(EventService::notFound);
    }

    @Transactional(readOnly = true)
    public List<EventSummary> list(UserDetailsImpl user) {
        boolean drafts = canManage(user);
        return repository.findAllByOrderByStartsAtAscNameAsc().stream().filter(event -> drafts || event.getStatus() != EventStatus.DRAFT)
                .map(event -> new EventSummary(event.getId(), event.getName(), event.getStartsAt(), event.getEndsAt(), event.getLocation(), event.getStatus())).toList();
    }

    @Transactional(readOnly = true)
    public EventDetail get(String id, UserDetailsImpl user) {
        ClubEvent event = event(id);
        requireVisible(event, user);
        return detail(event, user);
    }

    /** A draft does not exist for members. */
    void requireVisible(ClubEvent event, UserDetailsImpl user) {
        if (event.getStatus() == EventStatus.DRAFT && !canManage(user)) {
            throw notFound();
        }
    }

    /** Which live channel somebody gets. */
    @Transactional(readOnly = true)
    public EventChannels.Viewer viewer(String id, UserDetailsImpl user) {
        ClubEvent event = event(id);
        requireVisible(event, user);
        return canManage(user) ? EventChannels.Viewer.MANAGER : attendee(event, user).isPresent() ? EventChannels.Viewer.ATTENDEE : EventChannels.Viewer.MEMBER;
    }

    Optional<ClubEventAttendee> attendee(ClubEvent event, UserDetailsImpl user) {
        return participants.findFirstByEmailIgnoreCase(user.getUsername()).flatMap(member -> attendees.findByEventIdAndParticipantId(event.getId(), member.getId()));
    }

    EventDetail detail(ClubEvent event, UserDetailsImpl user) {
        ClubEventSetting setting = settings.current();
        return new EventDetail(event.getId(), event.getName(), event.getStartsAt(), event.getEndsAt(), event.getLocation(), event.getStatus(),
                event.getJoinMode() == JoinMode.LIST, attendee(event, user).map(attendee -> participation(event, attendee, setting)).orElse(null),
                canManage(user) ? management(event, setting) : null);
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
        apply(event, request);
        event.setJoinCode(newCode());
        return detail(repository.saveAndFlush(event), user);
    }

    @Transactional
    public EventDetail update(String id, EventRequest request, UserDetailsImpl user) {
        ClubEvent event = event(id);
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

    private static void apply(ClubEvent event, EventRequest request) {
        if (request.endsAt() != null && !request.endsAt().isAfter(request.startsAt())) {
            throw badRequest("The event has to end after its start");
        }
        if ((request.quorumType() == null) != (request.quorumValue() == null) || (request.quorumType() == QuorumType.PERCENT && request.quorumValue() > 100)) {
            throw badRequest("Invalid quorum");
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

    /** Members see it from now on. */
    @Transactional
    public EventDetail publish(String id, UserDetailsImpl user) {
        ClubEvent event = step(id, EventStatus.DRAFT, EventStatus.PLANNED);
        EventDetail detail = save(event, user);
        notifications.eventPublished(event, access.currentUser(user));
        return detail;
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

    private EventDetail save(ClubEvent event, UserDetailsImpl user) {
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
        if (event.getStatus() != EventStatus.ENDED) {
            throw conflict("The event has not ended");
        }
        return event;
    }

    /** A running event has to be ended first, so nobody loses it in the middle of a meeting. */
    @Transactional
    public void delete(String id) {
        ClubEvent event = event(id);
        if (event.getStatus() == EventStatus.RUNNING) {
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

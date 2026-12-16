package de.ct.manager.schedule.event;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.event.EventDtos.EventDetail;
import de.ct.manager.schedule.event.EventDtos.EventManagement;
import de.ct.manager.schedule.event.EventDtos.EventRequest;
import de.ct.manager.schedule.event.EventDtos.EventSummary;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserPermission;

/**
 * The events of the club. Members see name, time and place of the published ones; event administrators manage all of
 * them. An event goes DRAFT → PLANNED → RUNNING → ENDED; once ended it only can be deleted.
 */
@Service
public class EventService {

    private final ClubEventRepository repository;
    private final EventSettingsService settings;
    private final ParticipantRepository participants;
    private final MaintenanceAccess access;

    public EventService(ClubEventRepository repository, EventSettingsService settings, ParticipantRepository participants, MaintenanceAccess access) {
        this.repository = repository;
        this.settings = settings;
        this.participants = participants;
        this.access = access;
    }

    private boolean canManage(UserDetailsImpl user) {
        return access.holds(user, UserPermission.PERMISSION_EVENT_MANAGE);
    }

    private static ResponseStatusException notFound() {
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

    /** A draft does not exist for members. */
    @Transactional(readOnly = true)
    public EventDetail get(String id, UserDetailsImpl user) {
        ClubEvent event = event(id);
        boolean manager = canManage(user);
        if (!manager && event.getStatus() == EventStatus.DRAFT) {
            throw notFound();
        }
        return detail(event, manager);
    }

    private EventDetail detail(ClubEvent event, boolean manager) {
        return new EventDetail(event.getId(), event.getName(), event.getStartsAt(), event.getEndsAt(), event.getLocation(), event.getStatus(), manager ? management(event) : null);
    }

    private EventManagement management(ClubEvent event) {
        ClubEventSetting setting = settings.current();
        int votes = new VotingRights(setting).votes(participants.findAll(), event.getStartsAt().toLocalDate());
        return new EventManagement(event.getVersion(), event.getDescription(), event.getJoinMode(), event.getQuorumType(), event.getQuorumValue(), votes, quorum(event, votes),
                event.getChairperson(), event.getMinuteTaker(), event.getConvocation(), event.isDulyConvened(), event.isAgendaAnnounced(), event.getProceedings(),
                event.getStartedAt(), event.getEndedAt(), setting.getVotingStatuses().isEmpty(), setting.getPrivacyUrl() == null);
    }

    /** How many votes have to be present; percentages are rounded up. */
    static Integer quorum(ClubEvent event, int votes) {
        if (event.getQuorumType() == null) {
            return null;
        }
        return event.getQuorumType() == QuorumType.COUNT ? event.getQuorumValue() : Math.ceilDiv(votes * event.getQuorumValue(), 100);
    }

    @Transactional
    public EventDetail create(EventRequest request) {
        ClubEvent event = new ClubEvent();
        apply(event, request);
        return detail(repository.saveAndFlush(event), true);
    }

    @Transactional
    public EventDetail update(String id, EventRequest request) {
        ClubEvent event = event(id);
        if (!Objects.equals(event.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(ClubEvent.class, id);
        }
        if (event.getStatus() == EventStatus.ENDED) {
            throw conflict("The event has ended");
        }
        apply(event, request);
        return save(event);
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
    public EventDetail publish(String id) {
        return save(step(id, EventStatus.DRAFT, EventStatus.PLANNED));
    }

    @Transactional
    public EventDetail start(String id) {
        ClubEvent event = step(id, EventStatus.PLANNED, EventStatus.RUNNING);
        event.setStartedAt(Instant.now());
        return save(event);
    }

    @Transactional
    public EventDetail end(String id) {
        ClubEvent event = step(id, EventStatus.RUNNING, EventStatus.ENDED);
        event.setEndedAt(Instant.now());
        return save(event);
    }

    private ClubEvent step(String id, EventStatus from, EventStatus to) {
        ClubEvent event = event(id);
        if (event.getStatus() != from) {
            throw conflict("The event is " + event.getStatus());
        }
        event.setStatus(to);
        return event;
    }

    private EventDetail save(ClubEvent event) {
        event.setLastActivityAt(Instant.now());
        return detail(repository.saveAndFlush(event), true);
    }

    /** A running event has to be ended first, so nobody loses it in the middle of a meeting. */
    @Transactional
    public void delete(String id) {
        ClubEvent event = event(id);
        if (event.getStatus() == EventStatus.RUNNING) {
            throw conflict("The event is running");
        }
        repository.delete(event);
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

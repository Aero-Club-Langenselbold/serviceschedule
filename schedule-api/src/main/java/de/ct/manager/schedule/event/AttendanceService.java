package de.ct.manager.schedule.event;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.authentication.SignInAttempts;
import de.ct.manager.schedule.event.EventDtos.Attendance;
import de.ct.manager.schedule.event.EventDtos.Attendee;
import de.ct.manager.schedule.event.EventDtos.Candidate;
import de.ct.manager.schedule.event.EventDtos.EventDetail;
import de.ct.manager.schedule.event.EventDtos.YouthRepresentative;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.ClubClock;

/**
 * Who takes part in an event. Members join by themselves while it is running, event administrators enter the ones without
 * a device. Whoever left stays on the list but no longer counts as present. Every change locks the event first.
 */
@Service
public class AttendanceService {

    private static final int MAX_WRONG_CODES = 20;
    private static final int MAX_CANDIDATES = 20;

    private final ClubEventRepository events;
    private final ClubEventAttendeeRepository attendees;
    private final ParticipantRepository participants;
    private final EventSettingsService settings;
    private final EventService eventService;
    private final EventChannels channels;
    private final ClubEventPollRepository polls;
    private final MaintenanceAccess access;
    private final ClubClock clock;
    private final AchievementService achievements;
    private final SignInAttempts wrongCodes = new SignInAttempts("Joining events", MAX_WRONG_CODES, Duration.ofMinutes(15));

    public AttendanceService(ClubEventRepository events, ClubEventAttendeeRepository attendees, ParticipantRepository participants, EventSettingsService settings,
            EventService eventService, EventChannels channels, ClubEventPollRepository polls, MaintenanceAccess access, ClubClock clock,
            AchievementService achievements) {
        this.achievements = achievements;
        this.polls = polls;
        this.events = events;
        this.attendees = attendees;
        this.participants = participants;
        this.settings = settings;
        this.eventService = eventService;
        this.channels = channels;
        this.access = access;
        this.clock = clock;
    }

    // --- members

    /** {@code 404} for an unknown code, {@code 409} while the event is not running, {@code 429} after too many wrong ones. */
    @Transactional
    public EventDetail join(String typed, UserDetailsImpl user) {
        Participant member = self(user);
        String key = SignInAttempts.key(user.getUsername());
        wrongCodes.requireUnlocked(key, Clock.systemUTC());
        String id = events.findIdByJoinCode(JoinCode.normalize(typed)).orElse(null);
        if (id == null) {
            wrongCodes.recordFailure(key, Clock.systemUTC());
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown code");
        }
        wrongCodes.clear(key);
        return join(locked(id), member, user);
    }

    /** Without code, if the event allows it. */
    @Transactional
    public EventDetail joinFromList(String id, UserDetailsImpl user) {
        ClubEvent event = locked(id);
        Participant member = self(user);
        if (event.getJoinMode() != JoinMode.LIST) {
            throw new AccessDeniedException("The event needs its code");
        }
        return join(event, member, user);
    }

    private EventDetail join(ClubEvent event, Participant member, UserDetailsImpl user) {
        requireRunning(event);
        ClubEventAttendee attendee = find(event, member);
        if (attendee == null) {
            attendee = create(event, member);
        } else if (attendee.isPresent() && attendee.isSelfJoined()) {
            return eventService.detail(event, user);
        }
        attendee.joinWithDevice();
        attendees.save(attendee);
        attendanceChanged(event);
        // only by oneself: entered by an event administrator earns nothing
        achievements.award(user, Achievements.EVENT_JOINED);
        return eventService.detail(event, user);
    }

    @Transactional
    public EventDetail leave(String id, UserDetailsImpl user) {
        ClubEvent event = locked(id);
        requireRunning(event);
        ClubEventAttendee attendee = find(event, self(user));
        if (attendee == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Not a participant");
        }
        if (attendee.isPresent()) {
            attendee.setLeftAt(Instant.now());
            attendanceChanged(event);
        }
        return eventService.detail(event, user);
    }

    /** The member of the account; whoever is not in the member list can manage events but not take part. */
    private Participant self(UserDetailsImpl user) {
        return participants.findFirstByEmailIgnoreCase(user.getUsername()).orElseThrow(() -> new AccessDeniedException("Not in the member list"));
    }

    // --- event administrators

    @Transactional(readOnly = true)
    public Attendance list(String id) {
        return attendance(events.findById(id).orElseThrow(EventService::notFound));
    }

    /** Members by name, at most {@value #MAX_CANDIDATES}: to enter them or to choose the representative of the youth. */
    @Transactional(readOnly = true)
    public List<Candidate> candidates(String id, String search) {
        ClubEvent event = events.findById(id).orElseThrow(EventService::notFound);
        Set<String> present = attendees.findByEventIdOrderByNameAscIdAsc(event.getId()).stream().filter(attendee -> attendee.isPresent() && attendee.getParticipant() != null)
                .map(attendee -> attendee.getParticipant().getId()).collect(Collectors.toSet());
        List<String> words = List.of(search.replace(",", " ").strip().toLowerCase(Locale.ROOT).split("\\s+"));
        return participants.findAll().stream()
                .filter(member -> words.stream().allMatch(word -> member.getFullname().toLowerCase(Locale.ROOT).contains(word)))
                .sorted(Comparator.comparing(Participant::getFullname, String.CASE_INSENSITIVE_ORDER).thenComparing(Participant::getId)).limit(MAX_CANDIDATES)
                .map(member -> new Candidate(member.getId(), member.getFullname(), member.getMemberStatus(), present.contains(member.getId()))).toList();
    }

    @Transactional
    public Attendance add(String id, String participantId, UserDetailsImpl user) {
        ClubEvent event = locked(id);
        Participant member = member(participantId);
        requireRunning(event);
        ClubEventAttendee attendee = find(event, member);
        if (attendee == null || !attendee.isPresent()) {
            if (attendee == null) {
                attendee = create(event, member);
            }
            // also who was there with a device before: entered anew they vote outside of the application
            attendee.setLeftAt(null);
            attendee.setSelfJoined(false);
            attendee.setAddedBy(access.currentUser(user));
            attendees.save(attendee);
            attendanceChanged(event);
        }
        return attendance(event);
    }

    @Transactional
    public Attendance setLeft(String id, String attendeeId, boolean left) {
        ClubEvent event = locked(id);
        ClubEventAttendee attendee = attendees.findByIdAndEventId(attendeeId, id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attendee not found"));
        requireRunning(event);
        if (attendee.isPresent() == left) {
            attendee.setLeftAt(left ? Instant.now() : null);
            attendanceChanged(event);
            // their own page has to notice it too
            channels.changed(id);
        }
        return attendance(event);
    }

    /** Entered by mistake: gone as if never there. Not who joined by themselves, and nobody once a poll was opened: from then on they can only leave. */
    @Transactional
    public Attendance remove(String id, String attendeeId) {
        ClubEvent event = locked(id);
        ClubEventAttendee attendee = attendees.findByIdAndEventId(attendeeId, id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attendee not found"));
        requireRunning(event);
        if (attendee.isEverSelfJoined() || hadPoll(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The attendee joined or there was a poll already");
        }
        attendees.delete(attendee);
        attendees.flush();
        attendanceChanged(event);
        // drafts may exclude them
        channels.drafts(id);
        return attendance(event);
    }

    private boolean hadPoll(String id) {
        return polls.existsByEventIdAndStatusIn(id, List.of(ClubEventPoll.Status.OPEN, ClubEventPoll.Status.CLOSED));
    }

    /** The votes there are must not change while somebody votes. */
    private void requireNoOpenPoll(String id) {
        if (polls.existsByEventIdAndStatusIn(id, List.of(ClubEventPoll.Status.OPEN))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A poll is open");
        }
    }

    /** After a correction of the member list or the settings: the right to vote of everybody for the day they joined. */
    @Transactional
    public Attendance recheck(String id) {
        ClubEvent event = locked(id);
        requireRunning(event);
        requireNoOpenPoll(id);
        VotingRights rights = new VotingRights(settings.current());
        attendees.findByEventIdOrderByNameAscIdAsc(id).stream().filter(attendee -> attendee.getParticipant() != null)
                .forEach(attendee -> attendee.check(attendee.getParticipant(), rights, LocalDate.ofInstant(attendee.getJoinedAt(), clock.zone())));
        touch(event);
        channels.changed(id);
        return attendance(event);
    }

    /** Any member, whatever their own right to vote; {@code null}: nobody. */
    @Transactional
    public Attendance setYouthRepresentative(String id, String participantId) {
        ClubEvent event = locked(id);
        if (event.getStatus() == EventStatus.ENDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The event has ended");
        }
        Participant member = participantId == null ? null : member(participantId);
        if (member != null && !new VotingRights(settings.current()).youthVotesTogether()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The youth has no common vote");
        }
        requireNoOpenPoll(id);
        event.setYouthRepresentative(member);
        touch(event);
        channels.changed(id);
        return attendance(event);
    }

    // --- shared

    ClubEvent locked(String id) {
        return events.findForUpdate(id).orElseThrow(EventService::notFound);
    }

    static void requireRunning(ClubEvent event) {
        if (event.getStatus() != EventStatus.RUNNING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The event is not running");
        }
    }

    private Participant member(String id) {
        return participants.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown member"));
    }

    private ClubEventAttendee find(ClubEvent event, Participant member) {
        return attendees.findByEventIdAndParticipantId(event.getId(), member.getId()).orElse(null);
    }

    private ClubEventAttendee create(ClubEvent event, Participant member) {
        ClubEventAttendee attendee = new ClubEventAttendee();
        attendee.setEvent(event);
        attendee.setParticipant(member);
        attendee.setName(member.getFullname());
        attendee.check(member, new VotingRights(settings.current()), clock.today());
        return attendee;
    }

    private void attendanceChanged(ClubEvent event) {
        touch(event);
        channels.attendance(event.getId(), attendees.countByEventIdAndLeftAtIsNull(event.getId()));
    }

    private static void touch(ClubEvent event) {
        event.setLastActivityAt(Instant.now());
    }

    /** The votes there are on the day of the event and how many of them are present; {@code youth}: one of them is the common one. */
    record Votes(int present, int all, boolean youth, Integer quorum) {
    }

    Votes votes(ClubEvent event, List<ClubEventAttendee> all) {
        VotingRights rights = new VotingRights(settings.current());
        List<Participant> members = participants.findAll();
        LocalDate day = event.getStartsAt().toLocalDate();
        int votes = event.getFinalVotes() != null ? event.getFinalVotes() : rights.votes(members, day);
        boolean youthVote = rights.hasYouthVote(members, day);
        int present = (int) all.stream().filter(ClubEventAttendee::mayVote).count() + (youthVote && representativePresent(event, all) ? 1 : 0);
        return new Votes(present, votes, youthVote, EventService.quorum(event, votes));
    }

    private static boolean representativePresent(ClubEvent event, List<ClubEventAttendee> all) {
        return all.stream().anyMatch(attendee -> attendee.isPresent() && attendee.isOf(event.getYouthRepresentative()));
    }

    private Attendance attendance(ClubEvent event) {
        List<ClubEventAttendee> all = attendees.findByEventIdOrderByNameAscIdAsc(event.getId());
        Votes votes = votes(event, all);
        Participant representative = event.getYouthRepresentative();
        boolean removable = event.getStatus() == EventStatus.RUNNING && !hadPoll(event.getId());

        MaintenanceAccess.Names names = access.names(all.stream().map(ClubEventAttendee::getAddedBy).filter(Objects::nonNull).distinct().toList());
        return new Attendance(all.stream().map(attendee -> {
            Person addedBy = names.of(attendee.getAddedBy());
            return new Attendee(attendee.getId(), attendee.getName(), attendee.getMemberStatus(), attendee.getVotingReason(), attendee.getEligibleFrom(), attendee.getJoinedAt(),
                    attendee.getLeftAt(), attendee.isSelfJoined(), addedBy == null ? null : addedBy.name(), votes.youth() && attendee.isOf(representative),
                    removable && !attendee.isEverSelfJoined());
        }).toList(), (int) all.stream().filter(ClubEventAttendee::isPresent).count(), votes.present(), votes.all(), votes.quorum(), votes.youth(),
                representative == null ? null : new YouthRepresentative(representative.getId(), representative.getFullname(), representativePresent(event, all)));
    }
}

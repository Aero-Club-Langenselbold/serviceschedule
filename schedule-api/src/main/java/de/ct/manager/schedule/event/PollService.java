package de.ct.manager.schedule.event;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.event.ClubEventPoll.AnswerType;
import de.ct.manager.schedule.event.ClubEventPoll.CloseReason;
import de.ct.manager.schedule.event.ClubEventPoll.Status;
import de.ct.manager.schedule.event.PollDtos.Blocked;
import de.ct.manager.schedule.event.PollDtos.ExternalVotes;
import de.ct.manager.schedule.event.PollDtos.ExternalVotesRequest;
import de.ct.manager.schedule.event.PollDtos.NamedVote;
import de.ct.manager.schedule.event.PollDtos.Option;
import de.ct.manager.schedule.event.PollDtos.OptionResult;
import de.ct.manager.schedule.event.PollDtos.OwnVote;
import de.ct.manager.schedule.event.PollDtos.PollList;
import de.ct.manager.schedule.event.PollDtos.PollManagement;
import de.ct.manager.schedule.event.PollDtos.PollRequest;
import de.ct.manager.schedule.event.PollDtos.PollView;
import de.ct.manager.schedule.event.PollDtos.Result;
import de.ct.manager.schedule.event.PollDtos.VoteRequest;
import de.ct.manager.schedule.event.PollOption.Kind;
import de.ct.manager.schedule.event.VoteStore.PublicVote;
import de.ct.manager.schedule.event.VoteStore.Voter;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.user.UserDetailsImpl;

/**
 * The polls of an event. Only participants and event administrators see them, drafts only the latter; nobody, not even an
 * administrator, sees how an open poll is going. Managing a poll locks the event first, then the poll; voting locks the
 * poll only. Who voted what is never logged.
 */
@Service
public class PollService {

    static final int MAX_ANSWERS = 20;
    private static final int MIN_ANSWERS = 2;
    private static final int MAX_POLLS = 100;

    private final ClubEventPollRepository polls;
    private final ClubEventRepository events;
    private final ClubEventAttendeeRepository attendees;
    private final VoteStore votes;
    private final PollClosing closing;
    private final EventService eventService;
    private final AttendanceService attendance;
    private final EventChannels channels;
    private final NotificationService notifications;
    private final MaintenanceAccess access;
    private final ClubEventMotionRepository motions;

    public PollService(ClubEventMotionRepository motions, ClubEventPollRepository polls, ClubEventRepository events, ClubEventAttendeeRepository attendees, VoteStore votes, PollClosing closing,
            EventService eventService, AttendanceService attendance, EventChannels channels, NotificationService notifications,
            MaintenanceAccess access) {
        this.motions = motions;
        this.notifications = notifications;
        this.access = access;
        this.polls = polls;
        this.events = events;
        this.attendees = attendees;
        this.votes = votes;
        this.closing = closing;
        this.eventService = eventService;
        this.attendance = attendance;
        this.channels = channels;
    }

    // --- reading

    @Transactional(readOnly = true)
    public PollList list(String eventId, UserDetailsImpl user) {
        return list(visible(eventId, user), user);
    }

    /** Who chose what in a public poll, once its result is known. */
    @Transactional(readOnly = true)
    public List<NamedVote> votes(String eventId, String pollId, UserDetailsImpl user) {
        ClubEvent event = visible(eventId, user);
        ClubEventPoll poll = polls.findById(pollId).filter(found -> found.getEvent().getId().equals(event.getId()))
                .filter(found -> found.getStatus() != Status.DRAFT || eventService.canManage(user)).orElseThrow(PollService::notFound);
        if (poll.isAnonymous() || poll.getResultAt() == null) {
            throw conflict("There are no names to this poll");
        }
        Map<String, ClubEventAttendee> byId = attendees.findByEventIdOrderByNameAscIdAsc(eventId).stream().collect(Collectors.toMap(ClubEventAttendee::getId, Function.identity()));
        Map<Voter, List<String>> chosen = votes.publicVotes(pollId).stream()
                .collect(Collectors.groupingBy(vote -> new Voter(vote.attendeeId(), vote.youth()), Collectors.mapping(PublicVote::optionId, Collectors.toList())));
        return chosen.entrySet().stream().map(entry -> new NamedVote(byId.get(entry.getKey().attendeeId()).getName(), entry.getKey().youth(), entry.getValue()))
                .sorted(Comparator.comparing(NamedVote::name, String.CASE_INSENSITIVE_ORDER).thenComparing(NamedVote::youth)).toList();
    }

    private ClubEvent visible(String eventId, UserDetailsImpl user) {
        ClubEvent event = events.findById(eventId).orElseThrow(EventService::notFound);
        EventAccess.requireMeeting(event);
        if (!eventService.canManage(user) && eventService.attendee(event, user).isEmpty()) {
            throw new AccessDeniedException("Only for participants");
        }
        return event;
    }

    /** With the motions of the event, which the same people see. */
    PollList list(ClubEvent event, UserDetailsImpl user) {
        boolean manages = eventService.canManage(user);
        ClubEventAttendee attendee = eventService.attendee(event, user).orElse(null);
        Map<String, Map<Voter, Set<String>>> cast = attendee == null ? Map.of() : votes.castBy(attendee.getId());
        List<ClubEventPoll> all = polls.findByEventIdOrderByPositionAscIdAsc(event.getId());
        return new PollList(Instant.now(), all.stream().filter(poll -> manages || poll.getStatus() != Status.DRAFT)
                .map(poll -> view(poll, attendee, cast.getOrDefault(poll.getId(), Map.of()), manages)).toList(),
                MotionService.views(motions.findByEventIdOrderByPositionAscIdAsc(event.getId()), all));
    }

    private PollView view(ClubEventPoll poll, ClubEventAttendee attendee, Map<Voter, Set<String>> cast, boolean manages) {
        boolean started = poll.getStatus() != Status.DRAFT;
        OwnVote own = attendee == null || !started ? null : own(poll, attendee, false, cast);
        boolean castForYouth = cast.keySet().stream().anyMatch(Voter::youth);
        OwnVote youth = own != null && (castForYouth || representsYouth(poll, attendee)) ? own(poll, attendee, true, cast) : null;
        return new PollView(poll.getId(), poll.getPosition(), poll.getQuestion(), poll.getDescription(), poll.getMotion() == null ? null : poll.getMotion().getId(), poll.getType(), poll.getAnswerType(),
                poll.getOptions().stream().map(option -> new Option(option.getId(), option.getKind(), option.getLabel())).toList(), poll.getMaxChoices(), poll.getDurationSeconds(),
                poll.getStatus(), poll.getOpenedAt(), poll.getClosesAt(), poll.getClosedAt(), poll.getCloseReason(), own, youth, result(poll), manages ? management(poll) : null);
    }

    private static OwnVote own(ClubEventPoll poll, ClubEventAttendee attendee, boolean youth, Map<Voter, Set<String>> cast) {
        Set<String> chosen = cast.get(new Voter(attendee.getId(), youth));
        return new OwnVote(poll.getStatus() == Status.OPEN ? blocked(poll, attendee, youth) : null, chosen != null, chosen == null ? List.of() : List.copyOf(chosen));
    }

    private static boolean representsYouth(ClubEventPoll poll, ClubEventAttendee attendee) {
        return poll.isYouthVote() && attendee.isOf(poll.getEvent().getYouthRepresentative());
    }

    /** {@code null}: may vote. */
    private static Blocked blocked(ClubEventPoll poll, ClubEventAttendee attendee, boolean youth) {
        if (youth ? !representsYouth(poll, attendee) : attendee.getVotingReason() != VotingRights.Reason.ELIGIBLE) {
            return Blocked.NO_VOTE;
        }
        if (poll.getExclusions().contains(attendee.getId())) {
            return Blocked.EXCLUDED;
        }
        if (!attendee.isPresent()) {
            return Blocked.LEFT;
        }
        return attendee.votesOutside(poll.getOpenedAt()) ? Blocked.OUTSIDE : null;
    }

    private static Result result(ClubEventPoll poll) {
        if (poll.getResultAt() == null) {
            return null;
        }
        int abstentions = poll.getOptions().stream().filter(option -> option.getKind() == Kind.ABSTAIN).mapToInt(PollOption::getVotes).sum();
        boolean external = !poll.isAnonymous() && poll.getExternalBallots() > 0;
        return new Result(poll.getEntitledVotes(), poll.getBallots(), poll.getBallots() - abstentions, external ? poll.getExternalBallots() : null,
                poll.getOptions().stream().map(option -> new OptionResult(option.getId(), option.getVotes(), option.getExternalVotes())).toList(), poll.getResultAt(), poll.getCorrectedAt());
    }

    private PollManagement management(ClubEventPoll poll) {
        Integer voted = null;
        Integer entitled = null;
        Integer external = poll.getExternalLimit();
        if (poll.getStatus() == Status.OPEN) {
            Set<Voter> voters = votes.voters(poll);
            PollClosing.Entitled now = closing.entitled(poll, voters, PollClosing.now());
            voted = voters.size();
            entitled = now.inside();
            external = now.outside();
        }
        return new PollManagement(poll.getVersion(), List.copyOf(poll.getExclusions()), voted, entitled, external, poll.getQuorumVotes(), poll.getQuorumNeeded());
    }

    // --- drafts

    @Transactional
    public PollList create(String eventId, PollRequest request, UserDetailsImpl user) {
        ClubEvent event = editable(eventId);
        List<ClubEventPoll> existing = polls.findByEventIdOrderByPositionAscIdAsc(eventId);
        if (existing.size() >= MAX_POLLS) {
            throw conflict("Too many polls");
        }
        ClubEventPoll poll = new ClubEventPoll();
        poll.setEvent(event);
        poll.setPosition(existing.isEmpty() ? 0 : existing.getLast().getPosition() + 1);
        apply(poll, request, eventId);
        return saveDraft(poll, user);
    }

    @Transactional
    public PollList update(String eventId, String pollId, PollRequest request, UserDetailsImpl user) {
        ClubEventPoll poll = draft(eventId, pollId);
        if (!Objects.equals(poll.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(ClubEventPoll.class, pollId);
        }
        apply(poll, request, eventId);
        return saveDraft(poll, user);
    }

    private void apply(ClubEventPoll poll, PollRequest request, String eventId) {
        ClubEventMotion motion = request.motionId() == null ? null : motions.findInEvent(request.motionId(), eventId).orElseThrow(() -> badRequest("Unknown motion"));
        List<PollOption> options = new ArrayList<>();
        int maxChoices = 1;
        if (request.answerType() == AnswerType.YES_NO) {
            options.add(option(Kind.YES, null));
            options.add(option(Kind.NO, null));
        } else {
            List<String> answers = request.answers() == null ? List.of() : request.answers().stream().map(String::strip).toList();
            maxChoices = request.maxChoices() == null ? 1 : request.maxChoices();
            if (answers.size() < MIN_ANSWERS || answers.stream().map(answer -> answer.toLowerCase(Locale.ROOT)).distinct().count() < answers.size() || maxChoices > answers.size()) {
                throw badRequest("At least two different answers, and no more choices than answers");
            }
            answers.forEach(answer -> options.add(option(Kind.CUSTOM, answer)));
        }
        if (request.answerType() == AnswerType.YES_NO || request.abstention()) {
            options.add(option(Kind.ABSTAIN, null));
        }
        poll.setQuestion(request.question().strip());
        poll.setDescription(request.description() == null || request.description().isBlank() ? null : request.description().strip());
        poll.setMotion(motion);
        poll.setType(request.type());
        poll.setAnswerType(request.answerType());
        poll.setMaxChoices(maxChoices);
        poll.setDurationSeconds(request.durationSeconds());
        poll.getOptions().clear();
        poll.getOptions().addAll(options);
    }

    private static PollOption option(Kind kind, String label) {
        return new PollOption(UUID.randomUUID().toString(), kind, label, null, null);
    }

    @Transactional
    public PollList delete(String eventId, String pollId, UserDetailsImpl user) {
        ClubEventPoll poll = draft(eventId, pollId);
        ClubEvent event = poll.getEvent();
        polls.delete(poll);
        polls.flush();
        channels.drafts(eventId);
        return list(event, user);
    }

    /** The drafts change places among themselves. */
    @Transactional
    public PollList reorder(String eventId, List<String> pollIds, UserDetailsImpl user) {
        ClubEvent event = editable(eventId);
        Map<String, ClubEventPoll> drafts = polls.findByEventIdOrderByPositionAscIdAsc(eventId).stream().filter(poll -> poll.getStatus() == Status.DRAFT)
                .collect(Collectors.toMap(ClubEventPoll::getId, Function.identity()));
        if (pollIds.size() != drafts.size() || !drafts.keySet().equals(new HashSet<>(pollIds))) {
            throw badRequest("All drafts of the event, each once");
        }
        List<Integer> positions = drafts.values().stream().map(ClubEventPoll::getPosition).sorted().toList();
        for (int i = 0; i < positions.size(); i++) {
            drafts.get(pollIds.get(i)).setPosition(positions.get(i));
        }
        polls.flush();
        channels.drafts(eventId);
        return list(event, user);
    }

    /** § 34 BGB: whom a decision concerns has no vote in it, neither their own nor the one of the youth. */
    @Transactional
    public PollList exclude(String eventId, String pollId, List<String> attendeeIds, UserDetailsImpl user) {
        ClubEventPoll poll = draft(eventId, pollId);
        Set<String> known = attendees.findByEventIdOrderByNameAscIdAsc(eventId).stream().map(ClubEventAttendee::getId).collect(Collectors.toSet());
        if (!known.containsAll(attendeeIds)) {
            throw badRequest("Unknown attendee");
        }
        poll.getExclusions().retainAll(attendeeIds);
        poll.getExclusions().addAll(attendeeIds);
        return saveDraft(poll, user);
    }

    private PollList saveDraft(ClubEventPoll poll, UserDetailsImpl user) {
        polls.saveAndFlush(poll);
        channels.drafts(poll.getEvent().getId());
        return list(poll.getEvent(), user);
    }

    // --- the way of a poll

    @Transactional
    public PollList open(String eventId, String pollId, UserDetailsImpl user) {
        ClubEventPoll poll = draft(eventId, pollId);
        ClubEvent event = poll.getEvent();
        AttendanceService.requireRunning(event);
        List<ClubEventAttendee> all = attendees.findByEventIdOrderByNameAscIdAsc(eventId);
        AttendanceService.Votes present = attendance.votes(event, all);
        poll.setStatus(Status.OPEN);
        poll.setYouthVote(present.youth());
        poll.setQuorumVotes(present.present());
        poll.setQuorumNeeded(present.quorum());
        poll.setOpenedAt(PollClosing.now());
        poll.setClosesAt(poll.getDurationSeconds() == null ? null : poll.getOpenedAt().plusSeconds(poll.getDurationSeconds()));
        PollList list = changed(poll, user);
        notifications.pollOpened(poll, all.stream().filter(attendee -> attendee.getParticipant() != null && votesWithDevice(poll, attendee))
                .map(attendee -> attendee.getParticipant().getEmail()).toList(), access.currentUser(user));
        return list;
    }

    private static boolean votesWithDevice(ClubEventPoll poll, ClubEventAttendee attendee) {
        return blocked(poll, attendee, false) == null || blocked(poll, attendee, true) == null;
    }

    @Transactional
    public PollList extend(String eventId, String pollId, int seconds, UserDetailsImpl user) {
        attendance.locked(eventId);
        ClubEventPoll poll = locked(eventId, pollId);
        if (poll.getStatus() != Status.OPEN || poll.getClosesAt() == null || poll.isExpired(Instant.now())) {
            throw conflict("The poll is not open or has no time limit");
        }
        int duration = poll.getDurationSeconds() + seconds;
        if (duration > ClubEventPoll.MAX_SECONDS) {
            throw badRequest("A poll is open for a day at most");
        }
        poll.setDurationSeconds(duration);
        poll.setClosesAt(poll.getOpenedAt().plusSeconds(duration));
        return changed(poll, user);
    }

    @Transactional
    public PollList close(String eventId, String pollId, UserDetailsImpl user) {
        ClubEvent event = attendance.locked(eventId);
        ClubEventPoll poll = locked(eventId, pollId);
        if (poll.getStatus() != Status.OPEN) {
            throw conflict("The poll is not open");
        }
        closing.close(poll, CloseReason.MANUAL);
        touch(event);
        return list(event, user);
    }

    /** Of the current club. */
    @Transactional(readOnly = true)
    public List<ClubEventPollRepository.Due> due() {
        return polls.findDue(Instant.now());
    }

    @Transactional
    public void closeDue(String eventId, String pollId) {
        Optional<ClubEvent> event = events.findForUpdate(eventId);
        // closed or extended meanwhile
        event.flatMap(found -> polls.findForUpdate(pollId, eventId)).filter(poll -> poll.getStatus() == Status.OPEN && poll.isExpired(Instant.now()))
                .ifPresent(poll -> closing.close(poll, CloseReason.TIME_LIMIT));
    }

    /** The votes by show of hands or on paper. Only then the result is known; until the event ends they can be entered anew. */
    @Transactional
    public PollList enterExternalVotes(String eventId, String pollId, ExternalVotesRequest request, UserDetailsImpl user) {
        ClubEvent event = attendance.locked(eventId);
        ClubEventPoll poll = locked(eventId, pollId);
        AttendanceService.requireRunning(event);
        if (poll.getStatus() != Status.CLOSED || poll.getExternalLimit() == 0) {
            throw conflict("The poll has no votes outside of the application");
        }
        Map<String, Integer> counts = new HashMap<>();
        request.counts().forEach((ExternalVotes count) -> counts.merge(count.optionId(), count.votes(), Math::addExact));
        Map<String, Kind> kinds = poll.getOptions().stream().collect(Collectors.toMap(PollOption::getId, PollOption::getKind));
        if (counts.size() != request.counts().size() || !counts.keySet().equals(kinds.keySet()) || !isPossible(poll, request.ballots(), counts, kinds)) {
            throw badRequest("These votes cannot be on so many ballots");
        }
        closing.establish(poll, request.ballots(), counts);
        return changed(poll, user);
    }

    /** Every ballot has one to {@code maxChoices} different answers or only the abstention. */
    private static boolean isPossible(ClubEventPoll poll, int ballots, Map<String, Integer> counts, Map<String, Kind> kinds) {
        if (ballots > poll.getExternalLimit() || counts.values().stream().anyMatch(count -> count > ballots)) {
            return false;
        }
        int abstentions = counts.entrySet().stream().filter(count -> kinds.get(count.getKey()) == Kind.ABSTAIN).mapToInt(Map.Entry::getValue).sum();
        int choosing = ballots - abstentions;
        int choices = counts.values().stream().mapToInt(Integer::intValue).sum() - abstentions;
        return choosing <= choices && choices <= choosing * poll.getMaxChoices()
                && counts.entrySet().stream().allMatch(count -> kinds.get(count.getKey()) == Kind.ABSTAIN || count.getValue() <= choosing);
    }

    private PollList changed(ClubEventPoll poll, UserDetailsImpl user) {
        polls.saveAndFlush(poll);
        touch(poll.getEvent());
        channels.polls(poll.getEvent().getId());
        return list(poll.getEvent(), user);
    }

    // --- voting

    /**
     * For oneself or, as its representative, for the youth. {@code 403} without a vote, {@code 409} once the poll is closed, its time
     * is up or, in an anonymous one, after voting.
     */
    @Transactional
    public PollList vote(String eventId, String pollId, VoteRequest request, UserDetailsImpl user) {
        // first of all, so that everything read afterwards is as it was when the poll was opened
        ClubEventPoll poll = locked(eventId, pollId);
        ClubEvent event = visible(eventId, user);
        if (poll.getStatus() == Status.DRAFT) {
            throw notFound();
        }
        ClubEventAttendee attendee = eventService.attendee(event, user).orElseThrow(() -> new AccessDeniedException("Only for participants"));
        if (poll.getStatus() != Status.OPEN || poll.isExpired(Instant.now())) {
            throw conflict("The poll is closed");
        }
        if (blocked(poll, attendee, request.youth()) != null) {
            throw new AccessDeniedException("No vote in this poll");
        }
        requireValid(poll, request.optionIds());
        Voter voter = new Voter(attendee.getId(), request.youth());
        if (!poll.isAnonymous()) {
            votes.castPublic(pollId, voter, request.optionIds());
        } else if (!votes.castAnonymous(pollId, voter, request.optionIds())) {
            throw conflict("Voted already");
        }
        channels.voted(eventId);
        return list(event, user);
    }

    private static void requireValid(ClubEventPoll poll, List<String> optionIds) {
        Map<String, Kind> kinds = poll.getOptions().stream().collect(Collectors.toMap(PollOption::getId, PollOption::getKind));
        Set<String> chosen = new HashSet<>(optionIds);
        boolean abstains = chosen.stream().anyMatch(id -> kinds.get(id) == Kind.ABSTAIN);
        if (chosen.size() != optionIds.size() || !kinds.keySet().containsAll(chosen) || chosen.size() > (abstains ? 1 : poll.getMaxChoices())) {
            throw badRequest("Invalid choice");
        }
    }

    // --- shared

    /** Locks the event. Polls can be prepared before it starts. */
    private ClubEvent editable(String eventId) {
        ClubEvent event = attendance.locked(eventId);
        if (event.getStatus() == EventStatus.ENDED) {
            throw conflict("The event has ended");
        }
        return event;
    }

    private ClubEventPoll draft(String eventId, String pollId) {
        ClubEvent event = attendance.locked(eventId);
        ClubEventPoll poll = locked(eventId, pollId);
        if (event.getStatus() == EventStatus.ENDED || poll.getStatus() != Status.DRAFT) {
            throw conflict("The poll is no draft any more");
        }
        return poll;
    }

    private ClubEventPoll locked(String eventId, String pollId) {
        return polls.findForUpdate(pollId, eventId).orElseThrow(PollService::notFound);
    }

    private static void touch(ClubEvent event) {
        event.setLastActivityAt(Instant.now());
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Poll not found");
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}

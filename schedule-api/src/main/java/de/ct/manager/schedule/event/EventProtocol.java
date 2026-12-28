package de.ct.manager.schedule.event;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.event.ClubEventPoll.Status;
import de.ct.manager.schedule.tenant.ClubPdfHeader;
import de.ct.manager.schedule.util.ClubClock;

/**
 * The minutes of an event as PDF, for the signatures. Preliminary until the event ends. They never contain drafts, how an
 * open poll is going, e-mail addresses or whether a motion is carried: the latter is declared by the chairperson, there is
 * a line for it below every poll.
 */
@Service
public class EventProtocol {

    /** Not part of {@code toString}: the content. */
    public record File(String name, byte[] content) {

        @Override
        public String toString() {
            return "File[" + name + ", " + content.length + " bytes]";
        }
    }

    /** {@code youth}: cast for the youth. */
    record Name(String name, boolean youth) {
    }

    /** {@code names}: who chose which answer (by its id), {@code null} unless the poll is public and has its result. */
    record Poll(ClubEventPoll poll, List<String> excluded, Map<String, List<Name>> names) {
    }

    private static final byte[] REGULAR = font("NotoSans-Regular.ttf");
    private static final byte[] BOLD = font("NotoSans-Bold.ttf");

    private final ClubEventRepository events;
    private final ClubEventAttendeeRepository attendees;
    private final ClubEventPollRepository polls;
    private final VoteStore votes;
    private final AttendanceService attendance;
    private final ClubPdfHeader header;
    private final ClubClock clock;
    private final ClubEventMotionRepository motions;

    EventProtocol(ClubEventRepository events, ClubEventAttendeeRepository attendees, ClubEventPollRepository polls, VoteStore votes, AttendanceService attendance, ClubPdfHeader header,
            ClubClock clock, ClubEventMotionRepository motions) {
        this.motions = motions;
        this.events = events;
        this.attendees = attendees;
        this.polls = polls;
        this.votes = votes;
        this.attendance = attendance;
        this.header = header;
        this.clock = clock;
    }

    private static byte[] font(String name) {
        try {
            return new ClassPathResource("fonts/" + name).getContentAsByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Transactional(readOnly = true)
    public File create(String id, String language) {
        ClubEvent event = events.findById(id).orElseThrow(EventService::notFound);
        EventAccess.requireMeeting(event);
        ProtocolTexts texts = ProtocolTexts.of(language).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown language"));
        // the polls first: everybody who voted in a closed one is on the list that is read afterwards
        List<ClubEventPoll> shown = polls.findByEventIdOrderByPositionAscIdAsc(id).stream().filter(poll -> poll.getStatus() != Status.DRAFT).toList();
        List<ClubEventAttendee> present = attendees.findByEventIdOrderByNameAscIdAsc(id);
        Map<String, ClubEventAttendee> byId = present.stream().collect(Collectors.toMap(ClubEventAttendee::getId, Function.identity()));
        List<Poll> reports = shown.stream().map(poll -> new Poll(poll, present.stream().filter(attendee -> poll.getExclusions().contains(attendee.getId())).map(ClubEventAttendee::getName).toList(),
                poll.isAnonymous() || poll.getResultAt() == null ? null : names(poll, byId))).toList();

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new ProtocolPdf(texts, REGULAR, BOLD, this::local).write(output, event, attendance.votes(event, present), present, motions.findByEventIdOrderByPositionAscIdAsc(id), reports,
                clock.now(), header);
        boolean preliminary = event.getStatus() != EventStatus.ENDED;
        return new File(texts.get(preliminary ? "fileNamePreliminary" : "fileName") + "-" + DateTimeFormatter.ISO_LOCAL_DATE.format(event.getStartsAt()) + ".pdf", output.toByteArray());
    }

    private Map<String, List<Name>> names(ClubEventPoll poll, Map<String, ClubEventAttendee> byId) {
        return votes.publicVotes(poll.getId()).stream().collect(Collectors.groupingBy(VoteStore.PublicVote::optionId, Collectors.collectingAndThen(
                Collectors.mapping(vote -> new Name(byId.get(vote.attendeeId()).getName(), vote.youth()), Collectors.toList()),
                names -> names.stream().sorted(Comparator.comparing(Name::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Name::youth)).toList())));
    }

    private LocalDateTime local(Instant instant) {
        return LocalDateTime.ofInstant(instant, clock.zone());
    }
}

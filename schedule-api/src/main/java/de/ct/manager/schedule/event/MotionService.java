package de.ct.manager.schedule.event;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.event.ClubEventPoll.Status;
import de.ct.manager.schedule.event.PollDtos.MotionFile;
import de.ct.manager.schedule.event.PollDtos.MotionRequest;
import de.ct.manager.schedule.event.PollDtos.MotionView;
import de.ct.manager.schedule.event.PollDtos.Mover;
import de.ct.manager.schedule.event.PollDtos.MoverRequest;
import de.ct.manager.schedule.event.PollDtos.PollList;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.PhotoUpload;
import de.ct.manager.schedule.util.WebAddress;

/**
 * The motions (Anträge) of an event. Event administrators add them until the event ends, with a link, an uploaded file or
 * both; participants and event administrators read them, like the polls, and every change answers the polls with the
 * motions. A motion an opened poll decided on is locked ({@code 409}): the minutes show what was voted on.
 */
@Service
public class MotionService {

    public static final int MAX_FILE_BYTES = 10 * 1024 * 1024;
    static final int MAX_MOVERS = 20;
    private static final int MAX_MOTIONS = 100;

    /** What can be uploaded; the file is always sent as a download, never shown in the page. */
    static final Map<String, String> TYPES = Map.of("application/pdf", ".pdf", "image/png", ".png", "image/jpeg", ".jpg", "text/plain", ".txt",
            "application/msword", ".doc", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", ".docx",
            "application/vnd.oasis.opendocument.text", ".odt");

    private final ClubEventMotionRepository motions;
    private final ClubEventMotionFileRepository files;
    private final ClubEventPollRepository polls;
    private final ParticipantRepository participants;
    private final AttendanceService attendance;
    private final EventService eventService;
    private final PollService pollService;
    private final EventChannels channels;

    public MotionService(ClubEventMotionRepository motions, ClubEventMotionFileRepository files, ClubEventPollRepository polls, ParticipantRepository participants,
            AttendanceService attendance, EventService eventService, PollService pollService, EventChannels channels) {
        this.motions = motions;
        this.files = files;
        this.polls = polls;
        this.participants = participants;
        this.attendance = attendance;
        this.eventService = eventService;
        this.pollService = pollService;
        this.channels = channels;
    }

    /** The motions as the polls answer them. */
    static List<MotionView> views(List<ClubEventMotion> motions, List<ClubEventPoll> polls) {
        Set<String> locked = lockedIds(polls);
        return motions.stream().map(motion -> new MotionView(motion.getId(), motion.getPosition(), motion.getVersion(), motion.getTitle(), motion.getDescription(),
                motion.getUrl(), motion.hasFile() ? new MotionFile(motion.getFileName(), motion.getContentType(), motion.getSizeBytes()) : null,
                motion.getMovers().stream().map(mover -> new Mover(mover.getParticipant() == null ? null : mover.getParticipant().getId(), mover.getName())).toList(),
                locked.contains(motion.getId()))).toList();
    }

    /** The motions an opened poll decided on. */
    private static Set<String> lockedIds(List<ClubEventPoll> polls) {
        return polls.stream().filter(poll -> poll.getStatus() != Status.DRAFT && poll.getMotion() != null).map(poll -> poll.getMotion().getId()).collect(Collectors.toSet());
    }

    @Transactional
    public PollList create(String eventId, MotionRequest request, UserDetailsImpl user) {
        ClubEvent event = editable(eventId);
        List<ClubEventMotion> existing = motions.findByEventIdOrderByPositionAscIdAsc(eventId);
        if (existing.size() >= MAX_MOTIONS) {
            throw conflict("Too many motions");
        }
        ClubEventMotion motion = new ClubEventMotion();
        motion.setEvent(event);
        motion.setPosition(existing.isEmpty() ? 0 : existing.getLast().getPosition() + 1);
        apply(motion, request);
        return save(motion, user);
    }

    @Transactional
    public PollList update(String eventId, String motionId, MotionRequest request, UserDetailsImpl user) {
        ClubEventMotion motion = changeable(eventId, motionId);
        if (!Objects.equals(motion.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(ClubEventMotion.class, motionId);
        }
        apply(motion, request);
        return save(motion, user);
    }

    private void apply(ClubEventMotion motion, MotionRequest request) {
        List<MotionMover> movers = new ArrayList<>();
        Set<String> members = new HashSet<>();
        for (MoverRequest mover : request.movers()) {
            if (mover.participantId() != null) {
                Participant member = participants.findById(mover.participantId()).orElseThrow(() -> badRequest("Unknown member"));
                if (!members.add(member.getId())) {
                    throw badRequest("A member brought it in once");
                }
                movers.add(new MotionMover(member, shorten(member.getFullname(), MotionMover.NAME_LENGTH)));
            } else if (mover.name() == null || mover.name().isBlank()) {
                throw badRequest("A member or a name");
            } else {
                movers.add(new MotionMover(null, mover.name().strip()));
            }
        }
        motion.setTitle(request.title().strip());
        motion.setDescription(request.description() == null || request.description().isBlank() ? null : request.description().strip());
        motion.setUrl(WebAddress.check(request.url()));
        motion.getMovers().clear();
        motion.getMovers().addAll(movers);
    }

    private static String shorten(String text, int length) {
        return text.length() > length ? text.substring(0, length) : text;
    }

    /** Draft polls that referred to it lose the reference. */
    @Transactional
    public PollList delete(String eventId, String motionId, UserDetailsImpl user) {
        ClubEventMotion motion = changeable(eventId, motionId);
        polls.findByEventIdOrderByPositionAscIdAsc(eventId).stream().filter(poll -> poll.getMotion() != null && poll.getMotion().getId().equals(motionId))
                .forEach(poll -> poll.setMotion(null));
        polls.flush();
        files.findByMotionId(motionId).ifPresent(files::delete);
        motions.delete(motion);
        return changed(motion.getEvent(), user);
    }

    // --- the file

    /** Replaces the file of the motion: {@code 400} for an empty file or another type, {@code 413} above 10 MB. */
    @Transactional
    public PollList upload(String eventId, String motionId, MultipartFile upload, UserDetailsImpl user) {
        if (upload == null || upload.isEmpty()) {
            throw badRequest("The file is empty");
        }
        String contentType = upload.getContentType() == null ? "" : upload.getContentType().toLowerCase(Locale.ROOT).split(";")[0].strip();
        if (!TYPES.containsKey(contentType)) {
            throw badRequest("Only PDF, Word, OpenDocument, text, PNG and JPEG files can be uploaded");
        }
        if (upload.getSize() > MAX_FILE_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The file is larger than 10 MB");
        }
        byte[] data;
        try {
            data = upload.getBytes();
        } catch (IOException e) {
            throw badRequest("The file could not be read");
        }
        ClubEventMotion motion = changeable(eventId, motionId);
        ClubEventMotionFile file = files.findByMotionId(motionId).orElseGet(ClubEventMotionFile::new);
        file.setMotion(motion);
        file.setData(data);
        files.save(file);
        String name = PhotoUpload.filename(upload.getOriginalFilename());
        motion.setFileName(name == null ? null : shorten(name, ClubEventMotion.FILE_NAME_LENGTH));
        motion.setContentType(contentType);
        motion.setSizeBytes((long) data.length);
        return save(motion, user);
    }

    @Transactional
    public PollList deleteFile(String eventId, String motionId, UserDetailsImpl user) {
        ClubEventMotion motion = changeable(eventId, motionId);
        files.findByMotionId(motionId).ifPresent(files::delete);
        motion.setFileName(null);
        motion.setContentType(null);
        motion.setSizeBytes(null);
        return save(motion, user);
    }

    public record Download(String name, String contentType, byte[] data) {
    }

    /** For participants and event administrators, like the motion itself; {@code 404} without file. */
    @Transactional(readOnly = true)
    public Download download(String eventId, String motionId, UserDetailsImpl user) {
        ClubEventMotion motion = motions.findInEvent(motionId, eventId).orElseThrow(MotionService::notFound);
        if (!eventService.canManage(user) && eventService.attendee(motion.getEvent(), user).isEmpty()) {
            throw new AccessDeniedException("Only for participants");
        }
        ClubEventMotionFile file = motion.hasFile() ? files.findByMotionId(motionId).orElse(null) : null;
        if (file == null) {
            throw notFound();
        }
        String name = motion.getFileName() != null ? motion.getFileName() : "motion-" + (motion.getPosition() + 1) + TYPES.get(motion.getContentType());
        return new Download(name, motion.getContentType(), file.getData());
    }

    // --- shared

    /** Locks the event, so that a poll cannot be opened on the motion meanwhile. */
    private ClubEvent editable(String eventId) {
        ClubEvent event = attendance.locked(eventId);
        if (event.getStatus() == EventStatus.ENDED) {
            throw conflict("The event has ended");
        }
        return event;
    }

    private ClubEventMotion changeable(String eventId, String motionId) {
        editable(eventId);
        ClubEventMotion motion = motions.findInEvent(motionId, eventId).orElseThrow(MotionService::notFound);
        if (lockedIds(polls.findByEventIdOrderByPositionAscIdAsc(eventId)).contains(motionId)) {
            throw conflict("A poll was opened on the motion");
        }
        return motion;
    }

    private PollList save(ClubEventMotion motion, UserDetailsImpl user) {
        motions.saveAndFlush(motion);
        return changed(motion.getEvent(), user);
    }

    private PollList changed(ClubEvent event, UserDetailsImpl user) {
        motions.flush();
        event.setLastActivityAt(Instant.now());
        channels.polls(event.getId());
        return pollService.list(event, user);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Motion not found");
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}

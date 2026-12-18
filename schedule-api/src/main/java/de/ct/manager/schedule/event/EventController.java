package de.ct.manager.schedule.event;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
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
import de.ct.manager.schedule.event.PollDtos.ExclusionsRequest;
import de.ct.manager.schedule.event.PollDtos.MotionRequest;
import de.ct.manager.schedule.event.PollDtos.ExtendRequest;
import de.ct.manager.schedule.event.PollDtos.ExternalVotesRequest;
import de.ct.manager.schedule.event.PollDtos.NamedVote;
import de.ct.manager.schedule.event.PollDtos.OrderRequest;
import de.ct.manager.schedule.event.PollDtos.PollList;
import de.ct.manager.schedule.event.PollDtos.PollRequest;
import de.ct.manager.schedule.event.PollDtos.VoteRequest;
import de.ct.manager.schedule.security.AuthTokenFilter;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** Events of the club: every member reads them, event administrators manage them. Kiosk sessions do not get here. */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/events")
@RequiresModule(ClubModule.EVENTS)
@PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
public class EventController {

    private final EventService events;
    private final EventSettingsService settings;
    private final AttendanceService attendance;
    private final PollService polls;
    private final EventChannels channels;
    private final JwtUtils jwtUtils;
    private final EventProtocol protocol;
    private final MotionService motions;

    public EventController(EventService events, EventSettingsService settings, AttendanceService attendance, PollService polls, EventChannels channels,
            JwtUtils jwtUtils, EventProtocol protocol, MotionService motions) {
        this.motions = motions;
        this.protocol = protocol;
        this.polls = polls;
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

    @PostMapping("/{id}/start")
    public EventDetail start(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return events.start(id, currentUser);
    }

    @PostMapping("/{id}/end")
    public EventDetail end(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return events.end(id, currentUser);
    }

    // --- minutes

    /** A download of an ended event only counts as saved once the page reports it with the next endpoint. */
    @GetMapping("/{id}/protocol")
    public ResponseEntity<byte[]> protocol(@PathVariable String id, @RequestParam(defaultValue = "de") String lang) {
        EventProtocol.File file = protocol.create(id, lang);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.name()).build().toString()).body(file.content());
    }

    @PostMapping("/{id}/protocol/saved")
    public EventDetail protocolSaved(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return events.protocolSaved(id, currentUser);
    }

    @PostMapping("/{id}/protocol/waive")
    public EventDetail waiveProtocol(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return events.waiveProtocol(id, currentUser);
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

    @DeleteMapping("/{id}/attendees/{attendeeId}")
    public Attendance removeAttendee(@PathVariable String id, @PathVariable String attendeeId) {
        return attendance.remove(id, attendeeId);
    }

    @PostMapping("/{id}/attendees/recheck")
    public Attendance recheck(@PathVariable String id) {
        return attendance.recheck(id);
    }

    @PutMapping("/{id}/youth-representative")
    public Attendance setYouthRepresentative(@PathVariable String id, @Valid @RequestBody YouthRepresentativeRequest request) {
        return attendance.setYouthRepresentative(id, request.participantId());
    }

    // --- motions; every change answers the polls with the motions

    @PostMapping("/{id}/motions")
    public PollList createMotion(@PathVariable String id, @Valid @RequestBody MotionRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return motions.create(id, request, currentUser);
    }

    @PutMapping("/{id}/motions/{motionId}")
    public PollList updateMotion(@PathVariable String id, @PathVariable String motionId, @Valid @RequestBody MotionRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return motions.update(id, motionId, request, currentUser);
    }

    @DeleteMapping("/{id}/motions/{motionId}")
    public PollList deleteMotion(@PathVariable String id, @PathVariable String motionId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return motions.delete(id, motionId, currentUser);
    }

    @PutMapping(path = "/{id}/motions/{motionId}/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PollList uploadMotionFile(@PathVariable String id, @PathVariable String motionId, @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return motions.upload(id, motionId, file, currentUser);
    }

    @DeleteMapping("/{id}/motions/{motionId}/file")
    public PollList deleteMotionFile(@PathVariable String id, @PathVariable String motionId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return motions.deleteFile(id, motionId, currentUser);
    }

    /** Always a download with the type it was uploaded as, never shown in the page. */
    @GetMapping("/{id}/motions/{motionId}/file")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
    public ResponseEntity<byte[]> motionFile(@PathVariable String id, @PathVariable String motionId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        MotionService.Download file = motions.download(id, motionId, currentUser);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.contentType())).cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.name(), StandardCharsets.UTF_8).build().toString()).body(file.data());
    }

    // --- polls; every change answers all of them

    @GetMapping("/{id}/polls")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
    public PollList polls(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return polls.list(id, currentUser);
    }

    @GetMapping("/{id}/polls/{pollId}/votes")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
    public List<NamedVote> votes(@PathVariable String id, @PathVariable String pollId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return polls.votes(id, pollId, currentUser);
    }

    @PutMapping("/{id}/polls/{pollId}/vote")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
    public PollList vote(@PathVariable String id, @PathVariable String pollId, @Valid @RequestBody VoteRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser,
            HttpServletRequest http) {
        requireOwnSession(http);
        return polls.vote(id, pollId, request, currentUser);
    }

    @PostMapping("/{id}/polls")
    public PollList createPoll(@PathVariable String id, @Valid @RequestBody PollRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return polls.create(id, request, currentUser);
    }

    @PutMapping("/{id}/polls/order")
    public PollList orderPolls(@PathVariable String id, @Valid @RequestBody OrderRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return polls.reorder(id, request.pollIds(), currentUser);
    }

    @PutMapping("/{id}/polls/{pollId}")
    public PollList updatePoll(@PathVariable String id, @PathVariable String pollId, @Valid @RequestBody PollRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return polls.update(id, pollId, request, currentUser);
    }

    @DeleteMapping("/{id}/polls/{pollId}")
    public PollList deletePoll(@PathVariable String id, @PathVariable String pollId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return polls.delete(id, pollId, currentUser);
    }

    @PutMapping("/{id}/polls/{pollId}/exclusions")
    public PollList exclude(@PathVariable String id, @PathVariable String pollId, @Valid @RequestBody ExclusionsRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return polls.exclude(id, pollId, request.attendeeIds(), currentUser);
    }

    @PostMapping("/{id}/polls/{pollId}/open")
    public PollList openPoll(@PathVariable String id, @PathVariable String pollId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return polls.open(id, pollId, currentUser);
    }

    @PostMapping("/{id}/polls/{pollId}/extend")
    public PollList extendPoll(@PathVariable String id, @PathVariable String pollId, @Valid @RequestBody ExtendRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return polls.extend(id, pollId, request.seconds(), currentUser);
    }

    @PostMapping("/{id}/polls/{pollId}/close")
    public PollList closePoll(@PathVariable String id, @PathVariable String pollId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return polls.close(id, pollId, currentUser);
    }

    @PutMapping("/{id}/polls/{pollId}/external-votes")
    public PollList enterExternalVotes(@PathVariable String id, @PathVariable String pollId, @Valid @RequestBody ExternalVotesRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return polls.enterExternalVotes(id, pollId, request, currentUser);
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

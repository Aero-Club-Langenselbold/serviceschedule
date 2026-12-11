package de.ct.manager.schedule.request;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserRole;
import lombok.extern.slf4j.Slf4j;

/**
 * The bug list, shared by all clubs: the owner (author, the member of the signed in user's e-mail address) reads,
 * edits, comments and deletes their own requests, super administrators all of them; only super administrators change
 * the status and hear of new requests. Requests of others are {@code 404}, so ids cannot be probed. Administrators of
 * the club have the rights of every member here.
 */
@org.springframework.stereotype.Service
@Slf4j
public class RequestService {

    private static final Sort NEWEST_FIRST = Sort.by("createdAt").descending();

    private final RequestRepository requestRepository;
    private final ParticipantRepository participantRepository;
    private final NotificationService notificationService;
    private final UserRepository userRepository;

    public RequestService(RequestRepository requestRepository, ParticipantRepository participantRepository, NotificationService notificationService,
            UserRepository userRepository) {
        this.requestRepository = requestRepository;
        this.participantRepository = participantRepository;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
    }

    public static boolean isSuperAdmin(UserDetailsImpl user) {
        return user != null && user.getAuthorities().stream().anyMatch(authority -> UserRole.ROLE_SUPER_ADMIN.name().equals(authority.getAuthority()));
    }

    /** The owner: the author's e-mail address is the username (ignoring case); later the user of the request. */
    public static boolean isOwner(Request request, UserDetailsImpl user) {
        return user != null && request.getAuthor() != null && request.getAuthor().getEmail() != null
                && request.getAuthor().getEmail().equalsIgnoreCase(user.getUsername());
    }

    public static boolean mayAccess(Request request, UserDetailsImpl user) {
        return isSuperAdmin(user) || isOwner(request, user);
    }

    /** A request the caller may see, else {@code 404} (also for requests of others). */
    @Transactional(readOnly = true)
    public Request getRequest(String id, UserDetailsImpl user) {
        return withRights(findAccessible(id, user), user);
    }

    /** Whether a request with this id exists at all (decides between creating and updating on save). */
    public boolean exists(String id) {
        return id != null && !id.isEmpty() && requestRepository.existsById(id);
    }

    @Transactional(readOnly = true)
    public List<Request> getRequests(UserDetailsImpl user) {
        List<Request> requests = isSuperAdmin(user)
                ? requestRepository.findAll(NEWEST_FIRST)
                : requestRepository.findAllByAuthor_EmailIgnoreCase(user.getUsername(), NEWEST_FIRST);
        requests.forEach(request -> withRights(request, user));
        return requests;
    }

    @Transactional(readOnly = true)
    public Page<Request> getRequestsByPage(Pageable pageable, UserDetailsImpl user) {
        Page<Request> page = isSuperAdmin(user)
                ? requestRepository.findAll(pageable)
                : requestRepository.findAllByAuthor_EmailIgnoreCase(user.getUsername(), pageable);
        return page.map(request -> withRights(request, user));
    }

    /**
     * A new request: status OPEN whatever is sent, author = the member of the signed in user (none for users without
     * one). Announced to the super administrators.
     */
    @Transactional
    public Request createRequest(Request sent, UserDetailsImpl user) {
        Request request = new Request();
        request.setId(sent.getId() == null || sent.getId().isEmpty() ? UUID.randomUUID().toString() : sent.getId());
        copyContent(sent, request);
        request.setStatus(RequestStatus.OPEN);
        request.setAuthor(participantRepository.findFirstByEmailIgnoreCase(user.getUsername()).orElse(null));
        Request saved = requestRepository.save(request);
        notificationService.requestCreated(saved, actor(user));
        return withRights(saved, user);
    }

    /** Changes headline, description and type; the status only changes through {@link #changeStatus}. */
    @Transactional
    public Request updateRequest(Request sent, UserDetailsImpl user) {
        Request request = findAccessible(sent.getId(), user);
        copyContent(sent, request);
        return withRights(requestRepository.save(request), user);
    }

    /** Super administrators set the status (the controller checks the role); the author hears of a change. */
    @Transactional
    public Request changeStatus(String id, RequestStatus status, UserDetailsImpl user) {
        if (status == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status missing");
        }
        Request request = findAccessible(id, user);
        if (request.getStatus() != status) {
            request.setStatus(status);
            requestRepository.save(request);
            notificationService.requestStatusChanged(request, status, actor(user));
            log.info("User {} set the status of request {} to {}", user.getUsername(), id, status);
        }
        return withRights(request, user);
    }

    @Transactional
    public void deleteRequest(String id, UserDetailsImpl user) {
        Request request = findAccessible(id, user);
        requestRepository.delete(request);
        log.info("User {} deleted request {}", user.getUsername(), id);
    }

    Request findAccessible(String id, UserDetailsImpl user) {
        return requestRepository.findById(id == null ? "" : id)
                .filter(request -> mayAccess(request, user))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));
    }

    private static void copyContent(Request from, Request to) {
        to.setHeadline(from.getHeadline());
        to.setDescription(from.getDescription());
        if (from.getType() != null) {
            to.setType(from.getType());
        }
    }

    private Request withRights(Request request, UserDetailsImpl user) {
        request.setEditable(mayAccess(request, user));
        return request;
    }

    private User actor(UserDetailsImpl user) {
        return user == null ? null : userRepository.findByUsername(user.getUsername()).orElse(null);
    }
}

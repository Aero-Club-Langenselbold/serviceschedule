package de.ct.manager.schedule.request;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;

@org.springframework.stereotype.Service
public class RequestCommentService {

    private final RequestRepository requestRepository;
    private final RequestCommentRepository commentRepository;
    private final UserRepository userRepository;
    private final ParticipantRepository participantRepository;
    private final NotificationService notificationService;
    private final MembershipService memberships;

    public RequestCommentService(RequestRepository requestRepository, RequestCommentRepository commentRepository, UserRepository userRepository,
            ParticipantRepository participantRepository, NotificationService notificationService, MembershipService memberships) {
        this.requestRepository = requestRepository;
        this.commentRepository = commentRepository;
        this.userRepository = userRepository;
        this.participantRepository = participantRepository;
        this.notificationService = notificationService;
        this.memberships = memberships;
    }

    @Transactional(readOnly = true)
    public List<RequestCommentResponse> getComments(String requestId, UserDetailsImpl currentUser) {
        Request request = findAccessibleRequest(requestId, currentUser);
        List<RequestComment> comments = commentRepository.findAllByRequestOrderByCreatedAtAsc(request);

        List<String> usernames = comments.stream()
                .filter(comment -> comment.getAuthor() != null)
                .map(comment -> comment.getAuthor().getUsername())
                .distinct()
                .toList();
        Map<String, String> fullnames = participantRepository.findAllByEmailIn(usernames).stream()
                .collect(Collectors.toMap(Participant::getEmail, Participant::getFullname, (first, second) -> first));

        Map<String, String> fallbackNames = memberships.fallbackNames(comments.stream().map(RequestComment::getAuthor).toList());

        return comments.stream().map(comment -> toResponse(comment, fullnames, fallbackNames)).toList();
    }

    /**
     * Adds a comment; with {@code newStatus} CLOSED or REJECTED a super administrator closes or rejects the request in the same step.
     */
    @Transactional
    public RequestCommentResponse addComment(String requestId, String content, RequestStatus newStatus, UserDetailsImpl currentUser) {
        Request request = findAccessibleRequest(requestId, currentUser);
        if (request.getStatus() != RequestStatus.OPEN && request.getStatus() != RequestStatus.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only open requests can be commented");
        }
        if (newStatus != null) {
            if (newStatus != RequestStatus.CLOSED && newStatus != RequestStatus.REJECTED) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A comment can only close or reject a request");
            }
            if (!RequestService.isSuperAdmin(currentUser)) {
                throw new AccessDeniedException("Only super administrators close or reject requests");
            }
        }
        User author = userRepository.findByUsername(currentUser.getUsername())
                .orElseThrow(() -> new AccessDeniedException("Unknown user"));
        if (newStatus != null) {
            request.setStatus(newStatus);
            requestRepository.save(request);
            // the author hears of it (also with the comment, which they can read on the request)
            notificationService.requestStatusChanged(request, newStatus, author);
        }

        RequestComment comment = new RequestComment();
        comment.setRequest(request);
        comment.setAuthor(author);
        comment.setContent(content.strip());
        RequestComment saved = commentRepository.save(comment);

        String fullname = participantRepository.findByEmail(author.getUsername()).map(Participant::getFullname).orElse(null);
        return toResponse(saved, fullname == null ? Map.of() : Map.of(author.getUsername(), fullname), memberships.fallbackNames(List.of(author)));
    }

    // Same visibility as the request list: super administrators see everything, everybody else only their own
    // requests; others are 404 like unknown ones.
    private Request findAccessibleRequest(String requestId, UserDetailsImpl currentUser) {
        return requestRepository.findById(requestId)
                .filter(request -> RequestService.mayAccess(request, currentUser))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));
    }

    private RequestCommentResponse toResponse(RequestComment comment, Map<String, String> fullnames, Map<String, String> fallbackNames) {
        User author = comment.getAuthor();
        String name = author == null ? null : fullnames.getOrDefault(author.getUsername(), fallbackNames.get(author.getId()));
        return new RequestCommentResponse(comment.getId(), comment.getContent(), comment.getCreatedAt(), name);
    }
}

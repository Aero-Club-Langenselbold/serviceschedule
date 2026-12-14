package de.ct.manager.schedule.request;

import java.util.List;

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
        return commentRepository.findAllByRequestOrderByCreatedAtAsc(request).stream().map(RequestCommentService::toResponse).toList();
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
        comment.setAuthorName(nameOf(author));
        comment.setContent(content.strip());
        return toResponse(commentRepository.save(comment));
    }

    // Same visibility as the request list: super administrators see everything, everybody else only their own
    // requests; others are 404 like unknown ones.
    private Request findAccessibleRequest(String requestId, UserDetailsImpl currentUser) {
        return requestRepository.findById(requestId)
                .filter(request -> RequestService.mayAccess(request, currentUser))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));
    }

    /** As for the requests: the member, else the name kept with the membership; null for an account without membership here. */
    private String nameOf(User author) {
        return participantRepository.findFirstByEmailIgnoreCase(author.getUsername()).map(Participant::getFullname)
                .orElseGet(() -> memberships.fallbackNames(List.of(author)).get(author.getId()));
    }

    private static RequestCommentResponse toResponse(RequestComment comment) {
        return new RequestCommentResponse(comment.getId(), comment.getContent(), comment.getCreatedAt(), comment.getAuthorName());
    }
}

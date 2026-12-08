package de.ct.manager.schedule.request;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import lombok.extern.slf4j.Slf4j;

@org.springframework.stereotype.Service
@Slf4j
public class RequestService {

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

    /**
     * Saves a new or changed request. A new one is announced to the administrators, a changed status to the author
     * (nobody hears of their own action).
     */
    @Transactional
    public Request createOrUpdateRequest(Request request, UserDetailsImpl currentUser) {
        // the name is only kept by the backend, when the author's participant is removed
        request.setAuthorName(null);
        Request existingRequest = null;
        if (request.getId() == null || request.getId().isEmpty()) {
            request.setId(UUID.randomUUID().toString());
        } else {
            existingRequest = requestRepository.findById(request.getId()).orElse(null);
        }
        RequestStatus statusBefore = existingRequest == null ? null : existingRequest.getStatus();
        if (existingRequest == null) {
            // the author is the member of the signed in user, else the member sent (looked up, not taken as sent)
            Participant author = currentUser == null ? null : participantRepository.findByEmail(currentUser.getUsername()).orElse(null);
            if (author == null && request.getAuthor() != null && request.getAuthor().getId() != null) {
                author = participantRepository.findById(request.getAuthor().getId()).orElse(null);
            }
            request.setAuthor(author);
        } else {
            request.setAuthor(existingRequest.getAuthor());
            request.setAuthorName(existingRequest.getAuthorName());
            request.setCreatedAt(existingRequest.getCreatedAt());
        }
        Request saved = requestRepository.save(request);
        User actor = currentUser == null ? null : userRepository.findByUsername(currentUser.getUsername()).orElse(null);
        if (existingRequest == null) {
            notificationService.requestCreated(saved, actor);
        } else if (saved.getStatus() != statusBefore) {
            notificationService.requestStatusChanged(saved, saved.getStatus(), actor);
        }
        return saved;
    }

    public Request getRequestById(String id) {
        return requestRepository.findById(id).orElse(null);
    }

    public void deleteRequest(String id) {
        requestRepository.deleteById(id);
    }

    public List<Request> getAllRequests() {
        return requestRepository.findAll(Sort.by("createdAt").descending());
    }

    public List<Request> getUserRequests(String username) {
        Participant author = participantRepository.findByEmail(username).orElseThrow();

        return requestRepository.findAllByAuthor(Sort.by("createdAt").descending(), author);
    }

    public Page<Request> getRequestsByPage(Pageable pageable) {
        return requestRepository.findAll(pageable);
    }

    public Page<Request> getUserRequestsByPage(String username, Pageable pageable) {
        Participant author = participantRepository.findByEmail(username).orElseThrow();

        return requestRepository.findAllByAuthor(pageable, author);
    }
}

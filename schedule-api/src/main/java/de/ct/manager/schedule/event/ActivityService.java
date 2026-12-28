package de.ct.manager.schedule.event;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.event.EventDtos.Candidate;
import de.ct.manager.schedule.event.EventDtos.EventDetail;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.maintenance.MaintenanceTaskRepository;
import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;

/** Cancelling an activity and who organizes it. */
@Service
public class ActivityService {

    private static final int MAX_CANDIDATES = 20;

    private final EventAccess access;
    private final EventService events;
    private final ActivityViews views;
    private final ClubEventRepository repository;
    private final ClubEventRegistrationRepository registrations;
    private final ParticipantRepository participants;
    private final UserRepository users;
    private final MaintenanceTaskRepository tasks;
    private final MaintenanceAccess maintenanceAccess;
    private final NotificationService notifications;

    ActivityService(EventAccess access, EventService events, ActivityViews views, ClubEventRepository repository, ClubEventRegistrationRepository registrations,
            ParticipantRepository participants, UserRepository users, MaintenanceTaskRepository tasks, MaintenanceAccess maintenanceAccess, NotificationService notifications) {
        this.access = access;
        this.events = events;
        this.views = views;
        this.repository = repository;
        this.registrations = registrations;
        this.participants = participants;
        this.users = users;
        this.tasks = tasks;
        this.maintenanceAccess = maintenanceAccess;
        this.notifications = notifications;
    }

    /** Final. Tells everybody who did not decline; the details and the board stay. {@code 409} once it is over or cancelled. */
    @Transactional
    public EventDetail cancel(String id, UserDetailsImpl user) {
        ClubEvent event = access.lockedOrganized(id, user);
        if (event.getCancelledAt() != null || access.status(event) == EventStatus.ENDED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The activity is over or cancelled");
        }
        event.setCancelledAt(Instant.now());
        notifications.eventCancelled(event, registrations.findByEventId(id).stream().filter(registration -> registration.getStatus() != RegistrationStatus.DECLINED)
                .map(registration -> registration.getParticipant().getEmail()).toList(), maintenanceAccess.currentUser(user));
        access.touch(event);
        return events.save(event, user);
    }

    // --- organizers, named by event administrators

    /** Everybody who can become one: members who signed in before, so the account is really theirs. */
    @Transactional(readOnly = true)
    public List<Person> organizerCandidates(String id) {
        access.activity(id);
        return views.people(users.findSignedInMembers());
    }

    /** Replaces them. Who no longer is one also loses the tasks of this activity; an unknown account is {@code 400}. */
    @Transactional
    public EventDetail setOrganizers(String id, Set<String> userIds, UserDetailsImpl user) {
        ClubEvent event = access.lockedActivity(id);
        Map<String, User> known = event.getOrganizers().stream().collect(Collectors.toMap(User::getId, Function.identity()));
        users.findSignedInMembers().forEach(member -> known.putIfAbsent(member.getId(), member));
        if (!known.keySet().containsAll(userIds)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown user");
        }
        User actor = maintenanceAccess.currentUser(user);
        Set<String> before = event.getOrganizers().stream().map(User::getId).collect(Collectors.toSet());
        List.copyOf(event.getOrganizers()).stream().filter(organizer -> !userIds.contains(organizer.getId())).forEach(organizer -> {
            removeOrganizer(event, organizer.getId());
            notifications.eventOrganizerRemoved(event, organizer);
        });
        userIds.stream().filter(userId -> !before.contains(userId)).map(known::get).forEach(organizer -> {
            event.getOrganizers().add(organizer);
            notifications.eventOrganizerAdded(event, organizer, actor);
        });
        access.touch(event);
        return events.save(event, user);
    }

    private void removeOrganizer(ClubEvent event, String userId) {
        event.getOrganizers().removeIf(organizer -> organizer.getId().equals(userId));
        tasks.findAllByAssigneesId(userId).stream().filter(task -> task.getEvent() != null && task.getEvent().getId().equals(event.getId()))
                .forEach(task -> task.getAssignees().removeIf(assignee -> assignee.getId().equals(userId)));
    }

    /** The membership of the account ends: it organizes nothing any more, also if the member comes back. */
    @Transactional
    public void forget(User user) {
        repository.findByOrganizer(user.getId()).forEach(event -> removeOrganizer(event, user.getId()));
    }

    // --- members to invite

    /** Members by name, at most {@value #MAX_CANDIDATES}. {@code present}: on the list already. Only event administrators see the member status. */
    @Transactional(readOnly = true)
    public List<Candidate> members(String id, String search, UserDetailsImpl user) {
        access.organized(id, user);
        boolean manages = access.canManage(user);
        Set<String> registered = registrations.findByEventId(id).stream().map(registration -> registration.getParticipant().getId()).collect(Collectors.toCollection(HashSet::new));
        return search(participants.findAll(), search).stream()
                .map(member -> new Candidate(member.getId(), member.getFullname(), manages ? member.getMemberStatus() : null, registered.contains(member.getId()))).toList();
    }

    /** Whose name contains every word, in the order of the names. */
    static List<Participant> search(Collection<Participant> members, String search) {
        List<String> words = List.of(search.replace(",", " ").strip().toLowerCase(Locale.ROOT).split("\\s+"));
        return members.stream().filter(member -> words.stream().allMatch(word -> member.getFullname().toLowerCase(Locale.ROOT).contains(word)))
                .sorted(Comparator.comparing(Participant::getFullname, String.CASE_INSENSITIVE_ORDER).thenComparing(Participant::getId)).limit(MAX_CANDIDATES).toList();
    }
}

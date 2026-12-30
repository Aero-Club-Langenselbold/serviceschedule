package de.ct.manager.schedule.notification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.event.ClubEvent;
import de.ct.manager.schedule.event.ClubEventPoll;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceAccess.Names;
import de.ct.manager.schedule.maintenance.MaintenanceDefect;
import de.ct.manager.schedule.maintenance.MaintenanceTask;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.notification.NotificationDtos.ChecklistRef;
import de.ct.manager.schedule.notification.NotificationDtos.DefectSummary;
import de.ct.manager.schedule.notification.NotificationDtos.EventRef;
import de.ct.manager.schedule.notification.NotificationDtos.NotificationResponse;
import de.ct.manager.schedule.notification.NotificationDtos.NotificationsResponse;
import de.ct.manager.schedule.notification.NotificationDtos.RequestRef;
import de.ct.manager.schedule.notification.NotificationDtos.TaskRef;
import de.ct.manager.schedule.operations.OperationsChecklist;
import de.ct.manager.schedule.plugins.whatsapp.WhatsAppNotifier;
import de.ct.manager.schedule.request.Request;
import de.ct.manager.schedule.request.RequestStatus;
import de.ct.manager.schedule.tenant.CurrentTenant;
import de.ct.manager.schedule.tenant.ModulesChanged;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserPermission;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserRole;

/** Notifications in the header: created by other modules, read and dismissed by their recipient only; the same content also goes out by WhatsApp. */
@Service
public class NotificationService {

    /** The header shows the latest notifications only. */
    static final int LIMIT = 30;

    private final UserNotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final MaintenanceAccess access;
    private final CurrentTenant currentTenant;
    private final NotificationTexts texts;
    private final WhatsAppNotifier whatsApp;

    public NotificationService(UserNotificationRepository notificationRepository, UserRepository userRepository, MaintenanceAccess access,
            CurrentTenant currentTenant, NotificationTexts texts, WhatsAppNotifier whatsApp) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.access = access;
        this.currentTenant = currentTenant;
        this.texts = texts;
        this.whatsApp = whatsApp;
    }

    /**
     * Every notification is stored here: shown in the header and, except the ones about meetings, sent by WhatsApp. They all are of
     * the same kind and club.
     */
    private void send(List<UserNotification> notifications) {
        if (notifications.isEmpty()) {
            return;
        }
        notificationRepository.saveAll(notifications);
        if (!notifications.getFirst().getType().isSentByWhatsApp()) {
            return;
        }
        Names names = access.names(notifications.stream().map(UserNotification::getActor).toList());
        whatsApp.sendAfterCommit(notifications.getFirst().getTenantId(), notifications.stream()
                .map(notification -> {
                    NotificationResponse shown = toResponse(notification, names);
                    return new WhatsAppNotifier.Message(notification.getUser().getId(), notification.getUser().getUsername(), texts.of(shown), texts.path(shown));
                })
                .toList());
    }

    /** Tells the user that the defect was assigned to them; nobody is notified about their own action. */
    @Transactional
    public void defectAssigned(MaintenanceDefect defect, User assignee, User actor) {
        if (actor != null && Objects.equals(actor.getId(), assignee.getId())) {
            return;
        }
        UserNotification notification = new UserNotification();
        notification.setUser(assignee);
        notification.setType(NotificationType.DEFECT_ASSIGNED);
        notification.setTenantId(currentTenant.id());
        notification.setDefect(defect);
        notification.setActor(actor);
        send(List.of(notification));
    }

    /**
     * Tells the maintenance administrators (and the administrators of the club) of a new defect nobody was assigned to, so
     * somebody takes care of it; not the one who reported it.
     */
    @Transactional
    public void defectReported(MaintenanceDefect defect, User actor) {
        send(withAdministrators(userRepository.findMembersWithPermission(UserPermission.PERMISSION_MAINTENANCE_MANAGE)).stream()
                .filter(user -> actor == null || !Objects.equals(actor.getId(), user.getId()))
                .map(user -> {
                    UserNotification notification = new UserNotification();
                    notification.setUser(user);
                    notification.setType(NotificationType.DEFECT_REPORTED);
                    notification.setTenantId(currentTenant.id());
                    notification.setDefect(defect);
                    notification.setActor(actor);
                    return notification;
                }).toList());
    }

    /** An assignment that was taken back before it was read is not news anymore. */
    @Transactional
    public void defectUnassigned(MaintenanceDefect defect, User assignee) {
        notificationRepository.deleteUnreadByDefectAndUser(defect, assignee, NotificationType.DEFECT_ASSIGNED);
    }

    /**
     * Tells who approves checklists that one waits for approval: only the flight instructor it is assigned to, without one the users granted the operations right, the
     * administrators (who hold every right) and the flight instructors ({@code approvers}), each once; nobody is notified
     * about their own action.
     */
    @Transactional
    public void checklistSubmitted(OperationsChecklist checklist, User actor, List<User> approvers) {
        List<User> recipients;
        if (checklist.getInstructor() != null) {
            recipients = List.of(checklist.getInstructor());
        } else {
            List<User> holders = new ArrayList<>(userRepository.findMembersWithPermission(UserPermission.PERMISSION_OPERATIONS_MANAGE));
            holders.addAll(approvers);
            recipients = withAdministrators(holders);
        }
        send(recipients.stream()
                .filter(user -> actor == null || !Objects.equals(actor.getId(), user.getId()))
                .map(user -> {
                    UserNotification notification = new UserNotification();
                    notification.setUser(user);
                    notification.setType(NotificationType.CHECKLIST_SUBMITTED);
                    notification.setTenantId(currentTenant.id());
                    notification.setChecklist(checklist);
                    notification.setActor(actor);
                    return notification;
                }).toList());
    }

    /** Once one operations administrator approved the checklist, it is no news for the others anymore. */
    @Transactional
    public void checklistDone(OperationsChecklist checklist) {
        notificationRepository.markReadByChecklist(checklist, Instant.now());
    }

    /** A checklist sent back to be filled in again does not wait for approval anymore. */
    @Transactional
    public void checklistReopened(OperationsChecklist checklist) {
        notificationRepository.deleteUnreadByChecklist(checklist);
    }

    /**
     * The holders of a right together with the administrators of the club, each once: administrators get every
     * notification the administrators of an area get.
     */
    private List<User> withAdministrators(List<User> holders) {
        Map<String, User> recipients = new LinkedHashMap<>();
        holders.forEach(user -> recipients.putIfAbsent(user.getId(), user));
        userRepository.findMembersWithRole(UserRole.ROLE_ADMIN).forEach(user -> recipients.putIfAbsent(user.getId(), user));
        return List.copyOf(recipients.values());
    }

    /**
     * Tells the super administrators (who manage the bug list of all clubs) that a bug report or feature request was
     * created; not the one who created it.
     */
    @Transactional
    public void requestCreated(Request request, User actor) {
        send(userRepository.findAllBySuperAdminIsTrueAndDeletedAtIsNull().stream()
                .filter(user -> actor == null || !Objects.equals(actor.getId(), user.getId()))
                .map(user -> {
                    UserNotification notification = new UserNotification();
                    notification.setUser(user);
                    notification.setType(NotificationType.REQUEST_CREATED);
                    notification.setRequest(request);
                    notification.setActor(actor);
                    return notification;
                }).toList());
    }

    /**
     * Tells the author of a bug report or feature request (their account) that its status was changed; nobody is
     * notified about their own change, nothing happens without author or once the account is deleted.
     */
    @Transactional
    public void requestStatusChanged(Request request, RequestStatus status, User actor) {
        Optional.ofNullable(request.getAuthorUser())
                .filter(author -> !author.isDeleted())
                .filter(author -> actor == null || !Objects.equals(actor.getId(), author.getId()))
                .ifPresent(author -> {
                    UserNotification notification = new UserNotification();
                    notification.setUser(author);
                    notification.setType(NotificationType.REQUEST_STATUS_CHANGED);
                    notification.setRequest(request);
                    notification.setRequestStatus(status);
                    notification.setActor(actor);
                    send(List.of(notification));
                });
    }

    // --- events

    /** What event administrators are reminded of; there is at most one of them per event at a time. */
    private static final Set<NotificationType> REMINDERS =
            Set.of(NotificationType.EVENT_DELETION_DUE, NotificationType.EVENT_PROTOCOL_MISSING, NotificationType.EVENT_NOT_ENDED);

    /** Tells every member who signed in before, except whoever created it. */
    @Transactional
    public void eventPublished(ClubEvent event, User actor) {
        notifyAboutEvent(userRepository.findSignedInMembers(), NotificationType.EVENT_PUBLISHED, event, null, actor);
    }

    /** Once the event is over it is no news any more. */
    @Transactional
    public void eventEnded(ClubEvent event) {
        notificationRepository.deleteUnreadByEvent(event, Set.of(NotificationType.EVENT_PUBLISHED));
    }

    /** {@code voters}: the e-mail addresses of the participants who can vote with their device. */
    @Transactional
    public void pollOpened(ClubEventPoll poll, Collection<String> voters, User actor) {
        notifyAboutEvent(signedIn(voters), NotificationType.EVENT_POLL_OPENED, poll.getEvent(), poll, actor);
    }

    /** The accounts of these e-mail addresses (ignoring case) that signed in before. */
    private List<User> signedIn(Collection<String> emails) {
        Set<String> addresses = emails.stream().filter(Objects::nonNull).map(address -> address.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        return userRepository.findSignedInMembers().stream().filter(user -> addresses.contains(user.getUsername().toLowerCase(Locale.ROOT))).toList();
    }

    /** Nobody can vote any more. Deliberately not done when somebody votes: it would tell when they did. */
    @Transactional
    public void pollClosed(ClubEventPoll poll) {
        notificationRepository.deleteUnreadByPoll(poll);
    }

    /** Replaces the former reminder of this event, also where it was read. */
    @Transactional
    public void remindOfEvent(ClubEvent event, NotificationType reminder) {
        notificationRepository.deleteByEvent(event, REMINDERS);
        notifyAboutEvent(withAdministrators(userRepository.findMembersWithPermission(UserPermission.PERMISSION_EVENT_MANAGE)), reminder, event, null, null);
    }

    /** Somebody took care of the event. */
    @Transactional
    public void eventReminderDone(ClubEvent event) {
        notificationRepository.deleteUnreadByEvent(event, REMINDERS);
    }

    // --- activities

    /** {@code emails}: of the members invited or entered. */
    @Transactional
    public void eventInvited(ClubEvent event, Collection<String> emails, User actor) {
        notifyAboutEvent(signedIn(emails), NotificationType.EVENT_INVITED, event, null, actor);
    }

    @Transactional
    public void eventInvitationWithdrawn(ClubEvent event, String email) {
        signedIn(Arrays.asList(email)).forEach(user -> notificationRepository.deleteUnreadByEventAndUser(event, user, Set.of(NotificationType.EVENT_INVITED)));
    }

    @Transactional
    public void eventOrganizerAdded(ClubEvent event, User organizer, User actor) {
        notifyAboutEvent(List.of(organizer), NotificationType.EVENT_ORGANIZER_ADDED, event, null, actor);
    }

    /** Together with the tasks that were assigned to them there. */
    @Transactional
    public void eventOrganizerRemoved(ClubEvent event, User organizer) {
        notificationRepository.deleteUnreadByEventAndUser(event, organizer, Set.of(NotificationType.EVENT_ORGANIZER_ADDED, NotificationType.EVENT_TASK_ASSIGNED));
    }

    /** Replaces unread invitations: nobody can answer them any more. */
    @Transactional
    public void eventCancelled(ClubEvent event, Collection<String> emails, User actor) {
        notificationRepository.deleteUnreadByEvent(event, Set.of(NotificationType.EVENT_INVITED));
        notifyAboutEvent(signedIn(emails), NotificationType.EVENT_CANCELLED, event, null, actor);
    }

    @Transactional
    public void eventTaskAssigned(MaintenanceTask task, User assignee, User actor) {
        if (actor != null && Objects.equals(actor.getId(), assignee.getId())) {
            return;
        }
        UserNotification notification = new UserNotification();
        notification.setUser(assignee);
        notification.setType(NotificationType.EVENT_TASK_ASSIGNED);
        notification.setTenantId(currentTenant.id());
        notification.setEvent(task.getEvent());
        notification.setTask(task);
        notification.setActor(actor);
        send(List.of(notification));
    }

    @Transactional
    public void eventTaskUnassigned(MaintenanceTask task, User assignee) {
        notificationRepository.deleteUnreadByTaskAndUser(task, assignee);
    }

    // --- flight preparation

    /** Tells its administrators (and the ones of the club) that a source does not answer; replaces what is still unread about another one. */
    @Transactional
    public void flightDataMissing() {
        flightDataBack();
        send(withAdministrators(userRepository.findMembersWithPermission(UserPermission.PERMISSION_FLIGHT_PREPARATION_MANAGE)).stream().map(user -> {
            UserNotification notification = new UserNotification();
            notification.setUser(user);
            notification.setType(NotificationType.FLIGHT_DATA_MISSING);
            notification.setTenantId(currentTenant.id());
            return notification;
        }).toList());
    }

    /** Every source answers again. */
    @Transactional
    public void flightDataBack() {
        notificationRepository.deleteUnreadByTypes(Set.of(NotificationType.FLIGHT_DATA_MISSING), currentTenant.id());
    }

    private void notifyAboutEvent(List<User> recipients, NotificationType type, ClubEvent event, ClubEventPoll poll, User actor) {
        send(recipients.stream().filter(user -> actor == null || !Objects.equals(actor.getId(), user.getId())).map(user -> {
            UserNotification notification = new UserNotification();
            notification.setUser(user);
            notification.setType(type);
            notification.setTenantId(currentTenant.id());
            notification.setEvent(event);
            notification.setPoll(poll);
            notification.setActor(actor);
            return notification;
        }).toList());
    }

    @Transactional(readOnly = true)
    public NotificationsResponse getNotifications(UserDetailsImpl currentUser) {
        User user = access.currentUser(currentUser);
        List<UserNotification> notifications = notificationRepository.findLatest(user, currentTenant.idOrNone(), PageRequest.of(0, LIMIT));
        Names names = access.names(notifications.stream().map(UserNotification::getActor).toList());
        return new NotificationsResponse(notificationRepository.countUnread(user, currentTenant.idOrNone()),
                notifications.stream().map(notification -> toResponse(notification, names)).toList());
    }

    @Transactional
    public void markRead(String id, UserDetailsImpl currentUser) {
        UserNotification notification = notificationRepository.findOwn(id, access.currentUser(currentUser), currentTenant.idOrNone())
                .orElseThrow(() -> MaintenanceAccess.notFound("Notification"));
        if (notification.getReadAt() == null) {
            notification.setReadAt(Instant.now());
        }
    }

    @Transactional
    public void markAllRead(UserDetailsImpl currentUser) {
        Instant now = Instant.now();
        notificationRepository.findUnread(access.currentUser(currentUser), currentTenant.idOrNone()).forEach(notification -> notification.setReadAt(now));
    }

    /** What waits in a module that is switched off cannot be opened any more. */
    @EventListener
    @Transactional
    public void modulesChanged(ModulesChanged change) {
        List<NotificationType> types = Arrays.stream(NotificationType.values())
                .filter(type -> type.getModule() != null && change.switchedOff().contains(type.getModule())).toList();
        if (!types.isEmpty()) {
            notificationRepository.deleteUnreadByTypes(types, currentTenant.id());
        }
    }

    /** Named as in a sentence, "Eva Muster"; the lists of the application say "Muster, Eva". */
    private static Person actor(UserNotification notification, Names names) {
        Person actor = names.of(notification.getActor());
        if (actor == null || actor.name() == null) {
            return actor;
        }
        String[] parts = actor.name().split(", ", 2);
        return parts.length < 2 ? actor : new Person(actor.id(), (parts[1] + " " + parts[0]).trim());
    }

    private static NotificationResponse toResponse(UserNotification notification, Names names) {
        MaintenanceDefect defect = notification.getDefect();
        DefectSummary summary = defect == null ? null : new DefectSummary(defect.getId(), defect.getTitle(), defect.getAircraft().getId(),
                defect.getAircraft().getRegistration(), defect.getStatus());
        OperationsChecklist checklist = notification.getChecklist();
        ChecklistRef checklistRef = checklist == null ? null : new ChecklistRef(checklist.getId(), checklist.getAircraft().getId(),
                checklist.getAircraft().getRegistration(), checklist.getKind(), checklist.getDate(), checklist.getStatus());
        Request request = notification.getRequest();
        RequestRef requestRef = request == null ? null : new RequestRef(request.getId(), request.getHeadline(), request.getType(),
                notification.getRequestStatus() != null ? notification.getRequestStatus() : request.getStatus());
        ClubEvent event = notification.getEvent();
        EventRef eventRef = event == null ? null : new EventRef(event.getId(), event.getName(), event.getStartsAt(),
                notification.getPoll() == null ? null : notification.getPoll().getQuestion(),
                notification.getTask() == null ? null : new TaskRef(notification.getTask().getId(), notification.getTask().getTitle()));
        return new NotificationResponse(notification.getId(), notification.getType(), notification.getCreatedAt(), notification.getReadAt() != null,
                actor(notification, names), summary, checklistRef, requestRef, eventRef);
    }
}

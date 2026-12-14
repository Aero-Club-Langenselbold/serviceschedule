package de.ct.manager.schedule.notification;

import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceAccess.Names;
import de.ct.manager.schedule.maintenance.MaintenanceDefect;
import de.ct.manager.schedule.notification.NotificationDtos.ChecklistRef;
import de.ct.manager.schedule.notification.NotificationDtos.DefectSummary;
import de.ct.manager.schedule.notification.NotificationDtos.NotificationResponse;
import de.ct.manager.schedule.notification.NotificationDtos.NotificationsResponse;
import de.ct.manager.schedule.notification.NotificationDtos.RequestRef;
import de.ct.manager.schedule.operations.OperationsChecklist;
import de.ct.manager.schedule.request.Request;
import de.ct.manager.schedule.request.RequestStatus;
import de.ct.manager.schedule.tenant.CurrentTenant;
import de.ct.manager.schedule.tenant.ModulesChanged;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserPermission;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserRole;

/** Notifications in the header: created by other modules, read and dismissed by their recipient only. */
@Service
public class NotificationService {

    /** The header shows the latest notifications only. */
    static final int LIMIT = 30;

    private final UserNotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final MaintenanceAccess access;
    private final CurrentTenant currentTenant;

    public NotificationService(UserNotificationRepository notificationRepository, UserRepository userRepository, MaintenanceAccess access,
            CurrentTenant currentTenant) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.access = access;
        this.currentTenant = currentTenant;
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
        notificationRepository.save(notification);
    }

    /** An assignment that was taken back before it was read is not news anymore. */
    @Transactional
    public void defectUnassigned(MaintenanceDefect defect, User assignee) {
        notificationRepository.deleteUnreadByDefectAndUser(defect, assignee);
    }

    /**
     * Tells the operations administrators that a checklist waits for their approval: the users granted the right and
     * the administrators (who hold every right), each once; nobody is notified about their own action.
     */
    @Transactional
    public void checklistSubmitted(OperationsChecklist checklist, User actor) {
        withAdministrators(userRepository.findMembersWithPermission(UserPermission.PERMISSION_OPERATIONS_MANAGE)).stream()
                .filter(user -> actor == null || !Objects.equals(actor.getId(), user.getId()))
                .forEach(user -> {
                    UserNotification notification = new UserNotification();
                    notification.setUser(user);
                    notification.setType(NotificationType.CHECKLIST_SUBMITTED);
                    notification.setTenantId(currentTenant.id());
                    notification.setChecklist(checklist);
                    notification.setActor(actor);
                    notificationRepository.save(notification);
                });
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
        userRepository.findAllBySuperAdminIsTrueAndDeletedAtIsNull().stream()
                .filter(user -> actor == null || !Objects.equals(actor.getId(), user.getId()))
                .forEach(user -> {
                    UserNotification notification = new UserNotification();
                    notification.setUser(user);
                    notification.setType(NotificationType.REQUEST_CREATED);
                    notification.setRequest(request);
                    notification.setActor(actor);
                    notificationRepository.save(notification);
                });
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
                    notificationRepository.save(notification);
                });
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
        return new NotificationResponse(notification.getId(), notification.getType(), notification.getCreatedAt(), notification.getReadAt() != null,
                names.of(notification.getActor()), summary, checklistRef, requestRef);
    }
}

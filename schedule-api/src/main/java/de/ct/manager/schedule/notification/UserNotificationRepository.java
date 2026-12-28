package de.ct.manager.schedule.notification;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import de.ct.manager.schedule.event.ClubEvent;
import de.ct.manager.schedule.event.ClubEventPoll;
import de.ct.manager.schedule.maintenance.MaintenanceDefect;
import de.ct.manager.schedule.maintenance.MaintenanceTask;
import de.ct.manager.schedule.operations.OperationsChecklist;
import de.ct.manager.schedule.user.User;

/**
 * Notifications are a global table (the ones of the bug list have no club and are shown in every one), so Hibernate does not
 * keep the clubs apart here: what a user reads names the club ({@code CurrentTenant#idOrNone()}).
 */
public interface UserNotificationRepository extends JpaRepository<UserNotification, String> {

    @EntityGraph(attributePaths = { "actor", "defect", "defect.aircraft", "checklist", "checklist.aircraft", "request", "event", "poll", "task" })
    @Query("SELECT n FROM UserNotification n WHERE n.user = :user AND (n.tenantId IS NULL OR n.tenantId = :tenantId) ORDER BY n.createdAt DESC, n.id DESC")
    List<UserNotification> findLatest(User user, String tenantId, Pageable pageable);

    @Query("SELECT COUNT(n) FROM UserNotification n WHERE n.user = :user AND n.readAt IS NULL AND (n.tenantId IS NULL OR n.tenantId = :tenantId)")
    long countUnread(User user, String tenantId);

    @Query("SELECT n FROM UserNotification n WHERE n.id = :id AND n.user = :user AND (n.tenantId IS NULL OR n.tenantId = :tenantId)")
    Optional<UserNotification> findOwn(String id, User user, String tenantId);

    @Query("SELECT n FROM UserNotification n WHERE n.user = :user AND n.readAt IS NULL AND (n.tenantId IS NULL OR n.tenantId = :tenantId)")
    List<UserNotification> findUnread(User user, String tenantId);

    @Modifying
    @Query("DELETE FROM UserNotification n WHERE n.type IN :types AND n.tenantId = :tenantId AND n.readAt IS NULL")
    void deleteUnreadByTypes(Collection<NotificationType> types, String tenantId);

    @Modifying
    @Query("DELETE FROM UserNotification n WHERE n.user = :user AND n.tenantId = :tenantId")
    void deleteAllOfUser(User user, String tenantId);

    /** The ones of the bug list, for an account that goes. */
    @Modifying
    @Query("DELETE FROM UserNotification n WHERE n.user = :user AND n.tenantId IS NULL")
    void deleteAllOfUserWithoutClub(User user);

    @Modifying
    @Query("DELETE FROM UserNotification n WHERE n.defect = :defect AND n.user = :user AND n.type = :type AND n.readAt IS NULL")
    void deleteUnreadByDefectAndUser(MaintenanceDefect defect, User user, NotificationType type);

    @Modifying
    @Query("UPDATE UserNotification n SET n.readAt = :readAt WHERE n.checklist = :checklist AND n.readAt IS NULL")
    void markReadByChecklist(OperationsChecklist checklist, Instant readAt);

    @Modifying
    @Query("DELETE FROM UserNotification n WHERE n.checklist = :checklist AND n.readAt IS NULL")
    void deleteUnreadByChecklist(OperationsChecklist checklist);

    @Modifying
    @Query("DELETE FROM UserNotification n WHERE n.poll = :poll AND n.readAt IS NULL")
    void deleteUnreadByPoll(ClubEventPoll poll);

    @Modifying
    @Query("DELETE FROM UserNotification n WHERE n.event = :event AND n.type IN :types AND n.readAt IS NULL")
    void deleteUnreadByEvent(ClubEvent event, Collection<NotificationType> types);

    @Modifying
    @Query("DELETE FROM UserNotification n WHERE n.event = :event AND n.type IN :types")
    void deleteByEvent(ClubEvent event, Collection<NotificationType> types);

    @Modifying
    @Query("DELETE FROM UserNotification n WHERE n.event = :event AND n.user = :user AND n.type IN :types AND n.readAt IS NULL")
    void deleteUnreadByEventAndUser(ClubEvent event, User user, Collection<NotificationType> types);

    @Modifying
    @Query("DELETE FROM UserNotification n WHERE n.task = :task AND n.user = :user AND n.readAt IS NULL")
    void deleteUnreadByTaskAndUser(MaintenanceTask task, User user);
}

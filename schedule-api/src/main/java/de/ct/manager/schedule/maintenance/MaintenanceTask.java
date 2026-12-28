package de.ct.manager.schedule.maintenance;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.event.ClubEvent;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import de.ct.manager.schedule.user.User;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** A kanban card: one piece of work on an aircraft or for an activity of the events, never both. */
@Entity
@Table(name = "maintenance_task")
@Data
@EqualsAndHashCode(callSuper = true)
public class MaintenanceTask extends AbstractTenantEntity {

    /** {@code null} for the tasks of an event. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "aircraft_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceAircraft aircraft;

    /** {@code null} for the tasks of an aircraft. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ClubEvent event;

    /** Organizers of the event who take care of the task; always empty for the tasks of an aircraft. */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "maintenance_task_assignee",
            joinColumns = @JoinColumn(name = "task_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<User> assignees = new HashSet<>();

    /** Workshop visit whose board shows the task; null for tasks outside a workshop period. Same aircraft as the task. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workshop_slot_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceWorkshopSlot workshopSlot;

    /** Template the task was created from, null for tasks created by hand. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceTemplate template;

    /** Optional category of the task, e.g. "Rumpf". */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "task_category_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceTaskCategory taskCategory;

    /** Defect or finding the task resolves. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "defect_id", unique = true)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private MaintenanceDefect defect;

    @Column(length = 255, nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    /** {@code null} for the tasks of an event. */
    @Enumerated(EnumType.STRING)
    @Column(name = "skill_level", length = 20)
    private SkillLevel level = SkillLevel.BEGINNER;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private TaskStatus status = TaskStatus.OPEN;

    @Column
    private Integer durationMinutes;

    @Column
    private LocalDate deadline;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "done_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User doneBy;

    @Column
    private Instant doneAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "signed_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User signedBy;

    @Column
    private Instant signedAt;

    @OneToMany(mappedBy = "task", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<MaintenanceTaskChecklistItem> checklist = new ArrayList<>();

    @OneToMany(mappedBy = "task", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt ASC")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<MaintenanceTaskNote> notes = new ArrayList<>();

    @OneToMany(mappedBy = "task", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt DESC")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<MaintenanceTaskHistory> history = new ArrayList<>();

    /** Links to documents of the task itself, in addition to the ones of its template ({@link #allDocuments}). */
    @ElementCollection
    @CollectionTable(name = "maintenance_task_document", joinColumns = @JoinColumn(name = "task_id"))
    @OrderColumn(name = "position")
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<DocumentLink> documents = new ArrayList<>();

    /** The documents of the template followed by the own ones. */
    public List<DocumentLink> allDocuments() {
        List<DocumentLink> all = new ArrayList<>(template == null ? List.of() : template.getDocuments());
        all.addAll(documents);
        return all;
    }

    /** Before the template is deleted: its documents become own ones. */
    public void leaveTemplate() {
        List<DocumentLink> own = allDocuments().stream().map(link -> new DocumentLink(link.getTitle(), link.getUrl())).toList();
        documents.clear();
        documents.addAll(own);
        template = null;
    }

    /** Signed off tasks are locked until an administrator withdraws the sign-off. */
    public boolean isSigned() {
        return signedAt != null;
    }

    public void log(TaskHistoryAction action, User actor) {
        MaintenanceTaskHistory entry = new MaintenanceTaskHistory();
        entry.setTask(this);
        entry.setAction(action);
        entry.setActor(actor);
        history.add(0, entry);
    }
}

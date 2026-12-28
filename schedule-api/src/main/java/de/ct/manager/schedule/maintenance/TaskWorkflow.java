package de.ct.manager.schedule.maintenance;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.maintenance.MaintenanceAccess.Names;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.ChecklistItemResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectRef;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DocumentRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DocumentResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.HistoryResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.NoteResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskDetail;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskRef;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskSummary;
import de.ct.manager.schedule.maintenance.MaintenanceMaterialService.Target;
import de.ct.manager.schedule.maintenance.MaintenanceTaskRepository.ChecklistCounts;
import de.ct.manager.schedule.maintenance.MaintenanceTaskRepository.NoteCounts;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserPermission;

/**
 * What tasks of every board have in common, the ones of aircraft ({@link MaintenanceTaskService}) and of events: status,
 * checklist, notes, history, documents, order and copies. Whoever calls it finds the task (each board only its own ones),
 * checks the rights, holds the transaction and saves the task after a change. Only tasks of aircraft earn trophies.
 */
@Component
public class TaskWorkflow {

    private final MaintenanceTaskRepository taskRepository;
    private final MaintenanceMaterialService materialService;
    private final MaintenanceAccess access;
    private final AchievementService achievements;
    private final TaskPrerequisites prerequisites;

    public TaskWorkflow(MaintenanceTaskRepository taskRepository, MaintenanceMaterialService materialService, MaintenanceAccess access,
            AchievementService achievements, TaskPrerequisites prerequisites) {
        this.taskRepository = taskRepository;
        this.materialService = materialService;
        this.access = access;
        this.achievements = achievements;
        this.prerequisites = prerequisites;
    }

    // --- content

    /** What every kind of task has; anything that is no http(s) address among the documents is {@code 400}. */
    public static void apply(MaintenanceTask task, String title, String description, List<DocumentRequest> documents, Integer durationMinutes, LocalDate deadline,
            List<String> checklist) {
        task.setTitle(title.strip());
        task.setDescription(blankToNull(description));
        replaceDocuments(task.getDocuments(), documents);
        task.setDurationMinutes(durationMinutes);
        task.setDeadline(deadline);
        replaceChecklist(task, cleanChecklist(checklist));
    }

    public MaintenanceTask create(MaintenanceTask task, Set<String> prerequisiteIds, User actor) {
        task.log(TaskHistoryAction.CREATED, actor);
        MaintenanceTask saved = taskRepository.save(task);
        prerequisites.replace(saved, prerequisiteIds);
        award(saved, actor, Achievements.TASK_CREATED);
        return saved;
    }

    /** After the new content was applied. */
    public void update(MaintenanceTask task, Set<String> prerequisiteIds, User actor) {
        prerequisites.replace(task, prerequisiteIds);
        task.log(TaskHistoryAction.UPDATED, actor);
        // A new, unticked step means a finished task has work left again.
        if (task.getStatus() == TaskStatus.DONE && task.getChecklist().stream().anyMatch(item -> !item.isDone())) {
            markReopened(task, actor);
        }
    }

    /** A new task on the same board; open, nothing ticked, without notes, material, sign-off, defect and assignees. */
    public MaintenanceTask duplicate(MaintenanceTask original, String title, User actor) {
        MaintenanceTask copy = new MaintenanceTask();
        copy.setAircraft(original.getAircraft());
        copy.setWorkshopSlot(original.getWorkshopSlot());
        copy.setEvent(original.getEvent());
        copy.setTitle(title == null ? original.getTitle() : title);
        copy.setDescription(original.getDescription());
        // the copy has no template, so it takes over the documents of it too
        original.allDocuments().forEach(link -> copy.getDocuments().add(new DocumentLink(link.getTitle(), link.getUrl())));
        copy.setLevel(original.getLevel());
        copy.setDurationMinutes(original.getDurationMinutes());
        copy.setDeadline(original.getDeadline());
        copy.setTaskCategory(original.getTaskCategory());
        replaceChecklist(copy, original.getChecklist().stream().map(MaintenanceTaskChecklistItem::getText).toList());
        return create(copy, prerequisites.of(original).stream().map(TaskRef::id).collect(Collectors.toSet()), actor);
    }

    /** With the content of the template, on no board yet. */
    public static MaintenanceTask fromTemplate(MaintenanceTemplate template, User actor) {
        MaintenanceTask task = new MaintenanceTask();
        task.setTemplate(template);
        task.setTitle(template.getTitle());
        task.setDescription(template.getDescription());
        task.setLevel(template.getLevel());
        task.setDurationMinutes(template.getDurationMinutes());
        task.setTaskCategory(template.getTaskCategory());
        replaceChecklist(task, template.getChecklist());
        task.log(TaskHistoryAction.CREATED, actor);
        return task;
    }

    /** The tasks after it no longer wait for it. */
    public void delete(MaintenanceTask task) {
        prerequisites.removeAll(task);
        taskRepository.delete(task);
    }

    // --- status

    public void start(MaintenanceTask task, User actor) {
        requireStatus(task, TaskStatus.OPEN);
        markStarted(task, actor);
    }

    public void reset(MaintenanceTask task, User actor) {
        requireStatus(task, TaskStatus.IN_PROGRESS);
        task.setStatus(TaskStatus.OPEN);
        task.log(TaskHistoryAction.RESET, actor);
    }

    public void finish(MaintenanceTask task, User actor) {
        requireStatus(task, TaskStatus.IN_PROGRESS);
        markDone(task, actor);
    }

    public void reopen(MaintenanceTask task, User actor) {
        requireStatus(task, TaskStatus.DONE);
        markReopened(task, actor);
    }

    /**
     * Moves a task to any column of the board (drag and drop). Jumps over a column are logged as the
     * single steps they consist of, so the history reads the same as with the buttons.
     */
    public void moveTo(MaintenanceTask task, TaskStatus target, User actor) {
        while (task.getStatus() != target) {
            switch (task.getStatus()) {
                case OPEN -> markStarted(task, actor);
                case IN_PROGRESS -> {
                    if (target == TaskStatus.DONE) {
                        markDone(task, actor);
                    } else {
                        reset(task, actor);
                    }
                }
                case DONE -> markReopened(task, actor);
            }
        }
    }

    /** The checklist drives the status: the first tick starts the task, the last one finishes it, unticking reopens it. */
    public void toggleChecklistItem(MaintenanceTask task, String itemId, boolean done, User actor) {
        MaintenanceTaskChecklistItem item = task.getChecklist().stream().filter(candidate -> candidate.getId().equals(itemId)).findFirst()
                .orElseThrow(() -> MaintenanceAccess.notFound("Checklist item"));
        if (item.isDone() == done) {
            return;
        }
        if (done) {
            prerequisites.requireDone(task);
        }
        item.setDone(done);
        item.setDoneBy(done ? actor : null);
        item.setDoneAt(done ? Instant.now() : null);

        boolean allDone = task.getChecklist().stream().allMatch(MaintenanceTaskChecklistItem::isDone);
        if (done && task.getStatus() == TaskStatus.OPEN) {
            markStarted(task, actor);
        }
        if (allDone && task.getStatus() == TaskStatus.IN_PROGRESS) {
            markDone(task, actor);
        } else if (!done && task.getStatus() == TaskStatus.DONE) {
            markReopened(task, actor);
        }
    }

    /** {@code 409} unless the task and everything before it is done. */
    void requireSignable(MaintenanceTask task) {
        requireStatus(task, TaskStatus.DONE);
        prerequisites.requireDone(task);
    }

    // --- notes

    public void addNote(MaintenanceTask task, String content, User actor) {
        MaintenanceTaskNote note = new MaintenanceTaskNote();
        note.setTask(task);
        note.setAuthor(actor);
        note.setContent(content.strip());
        task.getNotes().add(note);
        task.log(TaskHistoryAction.NOTE_ADDED, actor);
    }

    /** Authors delete their own notes, who administers the kind of board all of them. */
    public void deleteNote(MaintenanceTask task, String noteId, UserDetailsImpl currentUser, User actor) {
        MaintenanceTaskNote note = task.getNotes().stream().filter(candidate -> candidate.getId().equals(noteId)).findFirst()
                .orElseThrow(() -> MaintenanceAccess.notFound("Note"));
        if (!canDeleteNote(note, currentUser)) {
            throw new AccessDeniedException("Note belongs to another user");
        }
        task.getNotes().remove(note);
        task.log(TaskHistoryAction.NOTE_DELETED, actor);
    }

    private boolean canDeleteNote(MaintenanceTaskNote note, UserDetailsImpl currentUser) {
        return MaintenanceAccess.isSameUser(note.getAuthor(), currentUser)
                || (note.getTask().getAircraft() != null ? access.canManage(currentUser) : access.holds(currentUser, UserPermission.PERMISSION_EVENT_MANAGE));
    }

    // --- responses

    /** The cards of a board, in the given order. */
    public List<TaskSummary> summaries(List<MaintenanceTask> tasks) {
        if (tasks.isEmpty()) {
            return List.of();
        }
        Map<String, ChecklistCounts> checklists = taskRepository.countChecklist(tasks).stream()
                .collect(Collectors.toMap(ChecklistCounts::getTaskId, Function.identity()));
        Map<String, Long> notes = taskRepository.countNotes(tasks).stream()
                .collect(Collectors.toMap(NoteCounts::getTaskId, NoteCounts::getTotal));
        Map<String, List<TaskRef>> before = prerequisites.of(tasks);
        Names names = access.names(tasks.stream().flatMap(task -> Stream.concat(Stream.of(task.getDoneBy(), task.getSignedBy()), task.getAssignees().stream())).toList());

        return tasks.stream().map(task -> {
            ChecklistCounts checklist = checklists.get(task.getId());
            return new TaskSummary(task.getId(), task.getAircraft() == null ? null : task.getAircraft().getId(), slotId(task), task.getTemplate() == null ? null : task.getTemplate().getId(), task.getTitle(),
                    task.getDescription(), task.getLevel(), task.getStatus(), task.getDurationMinutes(), task.getDeadline(), task.getTemplate() != null, defectRef(task.getDefect()),
                    checklist == null ? 0 : checklist.getTotal(), checklist == null ? 0 : checklist.getDone(),
                    notes.getOrDefault(task.getId(), 0L),
                    names.of(task.getDoneBy()), task.getDoneAt(), names.of(task.getSignedBy()), task.getSignedAt(),
                    MaintenanceTaskCategoryService.ref(task.getTaskCategory()), before.getOrDefault(task.getId(), List.of()), assignees(task, names));
        }).toList();
    }

    public TaskDetail detail(MaintenanceTask task, UserDetailsImpl currentUser) {
        // material belongs to the aircraft, tasks of events have none
        List<MaintenanceMaterialUsage> materials = task.getAircraft() == null ? List.of() : materialService.lines(Target.of(task));
        Names names = access.names(Stream.of(
                Stream.of(task.getDoneBy(), task.getSignedBy()),
                task.getChecklist().stream().map(MaintenanceTaskChecklistItem::getDoneBy),
                task.getNotes().stream().map(MaintenanceTaskNote::getAuthor),
                task.getAssignees().stream(),
                materials.stream().map(MaintenanceMaterialUsage::getUsedBy),
                task.getHistory().stream().map(MaintenanceTaskHistory::getActor))
                .flatMap(Function.identity()).toList());
        boolean locked = task.isSigned();
        MaintenanceAircraft aircraft = task.getAircraft();

        return new TaskDetail(task.getId(), aircraft == null ? null : aircraft.getId(), aircraft == null ? null : aircraft.getType() + " · " + aircraft.getRegistration(),
                aircraft == null ? null : aircraft.getType(), aircraft == null ? null : aircraft.getCategory(), slotId(task),
                task.getTitle(), task.getDescription(),
                documents(task.getTemplate() == null ? List.of() : task.getTemplate().getDocuments()), documents(task.getDocuments()), task.getLevel(), task.getStatus(),
                task.getDurationMinutes(), task.getDeadline(), task.getTemplate() != null, defectRef(task.getDefect()),
                names.of(task.getDoneBy()), task.getDoneAt(), names.of(task.getSignedBy()), task.getSignedAt(),
                task.getChecklist().stream()
                        .map(item -> new ChecklistItemResponse(item.getId(), item.getText(), item.isDone(), names.of(item.getDoneBy()), item.getDoneAt()))
                        .toList(),
                task.getNotes().stream()
                        .map(note -> new NoteResponse(note.getId(), note.getContent(), names.of(note.getAuthor()), note.getCreatedAt(),
                                !locked && canDeleteNote(note, currentUser)))
                        .toList(),
                materialService.responses(materials, names, currentUser, locked),
                task.getHistory().stream()
                        .map(entry -> new HistoryResponse(entry.getId(), entry.getAction(), names.of(entry.getActor()), entry.getCreatedAt()))
                        .toList(),
                MaintenanceTaskCategoryService.ref(task.getTaskCategory()), prerequisites.of(task), assignees(task, names));
    }

    private static List<Person> assignees(MaintenanceTask task, Names names) {
        return task.getAssignees().stream().map(names::of).sorted(Comparator.comparing(Person::name, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)).thenComparing(Person::id)).toList();
    }

    private static String slotId(MaintenanceTask task) {
        return task.getWorkshopSlot() == null ? null : task.getWorkshopSlot().getId();
    }

    private static DefectRef defectRef(MaintenanceDefect defect) {
        return defect == null ? null : new DefectRef(defect.getId(), defect.getTitle(), defect.getStatus());
    }

    // --- helpers

    public static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    public static List<String> cleanChecklist(List<String> checklist) {
        return checklist == null ? List.of() : checklist.stream().filter(Objects::nonNull).map(String::strip).filter(text -> !text.isEmpty()).toList();
    }

    /** Replaces the content, Hibernate tracks the collection instance. Anything that is no http(s) address is {@code 400}. */
    public static void replaceDocuments(List<DocumentLink> documents, List<DocumentRequest> requested) {
        List<DocumentLink> links = requested == null ? List.of()
                : requested.stream().map(link -> new DocumentLink(blankToNull(link.title()), MaintenanceInventoryService.website(link.url()))).toList();
        documents.clear();
        documents.addAll(links);
    }

    public static List<DocumentResponse> documents(Collection<DocumentLink> documents) {
        return documents.stream().map(link -> new DocumentResponse(link.getTitle(), link.getUrl())).toList();
    }

    /**
     * Items keep their position, so rows are updated in place instead of being deleted and inserted again
     * (which would clash with the unique position per task). A step stays ticked as long as its text stays the same.
     */
    private static void replaceChecklist(MaintenanceTask task, List<String> texts) {
        record Snapshot(String text, boolean done, User doneBy, Instant doneAt) {
        }
        List<MaintenanceTaskChecklistItem> items = task.getChecklist();
        List<Snapshot> previous = new ArrayList<>(items.stream()
                .map(item -> new Snapshot(item.getText(), item.isDone(), item.getDoneBy(), item.getDoneAt())).toList());

        for (int position = 0; position < texts.size(); position++) {
            String text = texts.get(position);
            Snapshot match = previous.stream().filter(snapshot -> snapshot.text().equals(text)).findFirst().orElse(null);
            previous.remove(match);

            MaintenanceTaskChecklistItem item;
            if (position < items.size()) {
                item = items.get(position);
            } else {
                item = new MaintenanceTaskChecklistItem();
                item.setTask(task);
                item.setPosition(position);
                items.add(item);
            }
            item.setText(text);
            item.setDone(match != null && match.done());
            item.setDoneBy(match != null ? match.doneBy() : null);
            item.setDoneAt(match != null ? match.doneAt() : null);
        }
        while (items.size() > texts.size()) {
            items.remove(items.size() - 1);
        }
    }

    /** Starting work (button, drag and drop or the first tick of the checklist). */
    private void markStarted(MaintenanceTask task, User actor) {
        prerequisites.requireDone(task);
        task.setStatus(TaskStatus.IN_PROGRESS);
        task.log(TaskHistoryAction.STARTED, actor);
        award(task, actor, Achievements.TASK_STARTED);
    }

    /** A finished task has no open steps: finishing it (button or drag and drop) ticks the remaining ones. */
    private void markDone(MaintenanceTask task, User actor) {
        prerequisites.requireDone(task);
        completeChecklist(task, actor);
        task.setStatus(TaskStatus.DONE);
        task.setDoneBy(actor);
        task.setDoneAt(Instant.now());
        task.log(TaskHistoryAction.FINISHED, actor);
        // beginners' tasks and the ones for experienced members (workshop lead included) have a trophy each
        award(task, actor, task.getLevel() == SkillLevel.BEGINNER ? Achievements.BEGINNER_TASK_DONE : Achievements.ADVANCED_TASK_DONE);
    }

    static void completeChecklist(MaintenanceTask task, User actor) {
        Instant now = Instant.now();
        for (MaintenanceTaskChecklistItem item : task.getChecklist()) {
            if (!item.isDone()) {
                item.setDone(true);
                item.setDoneBy(actor);
                item.setDoneAt(now);
            }
        }
    }

    private static void markReopened(MaintenanceTask task, User actor) {
        task.setStatus(TaskStatus.IN_PROGRESS);
        task.setDoneBy(null);
        task.setDoneAt(null);
        task.log(TaskHistoryAction.REOPENED, actor);
    }

    private static void requireStatus(MaintenanceTask task, TaskStatus status) {
        if (task.getStatus() != status) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Task is " + task.getStatus() + ", expected " + status);
        }
    }

    private void award(MaintenanceTask task, User actor, String achievement) {
        if (task.getAircraft() != null) {
            achievements.award(actor, achievement);
        }
    }
}

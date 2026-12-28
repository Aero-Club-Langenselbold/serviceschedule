package de.ct.manager.schedule.event;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.event.EventTaskDtos.EventTaskRequest;
import de.ct.manager.schedule.maintenance.BoardScope;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.ImportResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskDetail;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskSummary;
import de.ct.manager.schedule.maintenance.MaintenanceTask;
import de.ct.manager.schedule.maintenance.MaintenanceTaskCategoryService;
import de.ct.manager.schedule.maintenance.MaintenanceTaskRepository;
import de.ct.manager.schedule.maintenance.MaintenanceTemplate;
import de.ct.manager.schedule.maintenance.MaintenanceTemplateRepository;
import de.ct.manager.schedule.maintenance.TaskStatus;
import de.ct.manager.schedule.maintenance.TaskWorkflow;
import de.ct.manager.schedule.maintenance.TemplatePrerequisites;
import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;

/**
 * The board of an activity, for its organizers and event administrators only, also after it was cancelled or is over. Works
 * like the boards of the maintenance ({@link TaskWorkflow}), with assignees and without level, visit, defect, material and
 * sign-off. Every task is looked up within its event: the ones of the maintenance or of another activity are unknown.
 */
@Service
public class EventTaskService {

    private final EventAccess access;
    private final EventChannels channels;
    private final MaintenanceTaskRepository tasks;
    private final MaintenanceTemplateRepository templates;
    private final MaintenanceTaskCategoryService categories;
    private final TemplatePrerequisites templatePrerequisites;
    private final TaskWorkflow workflow;
    private final MaintenanceAccess maintenanceAccess;
    private final NotificationService notifications;

    EventTaskService(EventAccess access, EventChannels channels, MaintenanceTaskRepository tasks, MaintenanceTemplateRepository templates, MaintenanceTaskCategoryService categories,
            TemplatePrerequisites templatePrerequisites, TaskWorkflow workflow, MaintenanceAccess maintenanceAccess, NotificationService notifications) {
        this.access = access;
        this.channels = channels;
        this.tasks = tasks;
        this.templates = templates;
        this.categories = categories;
        this.templatePrerequisites = templatePrerequisites;
        this.workflow = workflow;
        this.maintenanceAccess = maintenanceAccess;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<TaskSummary> list(String eventId, UserDetailsImpl user) {
        access.organized(eventId, user);
        return workflow.summaries(tasks.findAllByEventIdOrderByTitleAscIdAsc(eventId));
    }

    @Transactional(readOnly = true)
    public TaskDetail get(String eventId, String id, UserDetailsImpl user) {
        access.organized(eventId, user);
        return workflow.detail(find(eventId, id), user);
    }

    private MaintenanceTask find(String eventId, String id) {
        return tasks.findByIdAndEventId(id, eventId).orElseThrow(() -> MaintenanceAccess.notFound("Task"));
    }

    // --- content

    @Transactional
    public TaskDetail create(String eventId, EventTaskRequest request, UserDetailsImpl user) {
        ClubEvent event = access.organized(eventId, user);
        User actor = maintenanceAccess.currentUser(user);
        MaintenanceTask task = new MaintenanceTask();
        task.setEvent(event);
        task.setLevel(null);
        apply(task, request);
        Set<User> added = assign(task, request.assigneeIds());
        MaintenanceTask saved = workflow.create(task, request.prerequisiteIds(), actor);
        added.forEach(assignee -> notifications.eventTaskAssigned(saved, assignee, actor));
        return changed(event, saved, user);
    }

    @Transactional
    public TaskDetail update(String eventId, String id, EventTaskRequest request, UserDetailsImpl user) {
        return change(eventId, id, user, (task, actor) -> {
            apply(task, request);
            assign(task, request.assigneeIds()).forEach(assignee -> notifications.eventTaskAssigned(task, assignee, actor));
            workflow.update(task, request.prerequisiteIds(), actor);
        });
    }

    private void apply(MaintenanceTask task, EventTaskRequest request) {
        TaskWorkflow.apply(task, request.title(), request.description(), request.documents(), request.durationMinutes(), request.deadline(), request.checklist());
        task.setTaskCategory(categories.resolve(BoardScope.EVENT, request.taskCategoryId()));
    }

    /** Only organizers of the activity, as nobody else sees the board; {@code null} keeps them. Answers the new ones. */
    private Set<User> assign(MaintenanceTask task, Set<String> userIds) {
        if (userIds == null) {
            return Set.of();
        }
        Map<String, User> organizers = task.getEvent().getOrganizers().stream().collect(Collectors.toMap(User::getId, Function.identity()));
        if (!organizers.keySet().containsAll(userIds)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only organizers can be assigned");
        }
        Set<String> before = task.getAssignees().stream().map(User::getId).collect(Collectors.toSet());
        List.copyOf(task.getAssignees()).stream().filter(assignee -> !userIds.contains(assignee.getId())).forEach(assignee -> {
            task.getAssignees().removeIf(other -> other.getId().equals(assignee.getId()));
            notifications.eventTaskUnassigned(task, assignee);
        });
        Set<User> added = userIds.stream().filter(userId -> !before.contains(userId)).map(organizers::get).collect(Collectors.toCollection(LinkedHashSet::new));
        task.getAssignees().addAll(added);
        return added;
    }

    /** A copy on the same board without assignees. */
    @Transactional
    public TaskDetail duplicate(String eventId, String id, String title, UserDetailsImpl user) {
        ClubEvent event = access.organized(eventId, user);
        return changed(event, workflow.duplicate(find(eventId, id), title, maintenanceAccess.currentUser(user)), user);
    }

    @Transactional
    public void delete(String eventId, String id, UserDetailsImpl user) {
        ClubEvent event = access.organized(eventId, user);
        workflow.delete(find(eventId, id));
        tasks.flush();
        touched(event);
    }

    // --- status, checklist, notes

    @Transactional
    public TaskDetail moveTo(String eventId, String id, TaskStatus status, UserDetailsImpl user) {
        return change(eventId, id, user, (task, actor) -> workflow.moveTo(task, status, actor));
    }

    @Transactional
    public TaskDetail start(String eventId, String id, UserDetailsImpl user) {
        return change(eventId, id, user, workflow::start);
    }

    @Transactional
    public TaskDetail reset(String eventId, String id, UserDetailsImpl user) {
        return change(eventId, id, user, workflow::reset);
    }

    @Transactional
    public TaskDetail finish(String eventId, String id, UserDetailsImpl user) {
        return change(eventId, id, user, workflow::finish);
    }

    @Transactional
    public TaskDetail reopen(String eventId, String id, UserDetailsImpl user) {
        return change(eventId, id, user, workflow::reopen);
    }

    @Transactional
    public TaskDetail toggleChecklistItem(String eventId, String id, String itemId, boolean done, UserDetailsImpl user) {
        return change(eventId, id, user, (task, actor) -> workflow.toggleChecklistItem(task, itemId, done, actor));
    }

    @Transactional
    public TaskDetail addNote(String eventId, String id, String content, UserDetailsImpl user) {
        return change(eventId, id, user, (task, actor) -> workflow.addNote(task, content, actor));
    }

    @Transactional
    public TaskDetail deleteNote(String eventId, String id, String noteId, UserDetailsImpl user) {
        return change(eventId, id, user, (task, actor) -> workflow.deleteNote(task, noteId, user, actor));
    }

    // --- templates

    /** Creates a task of every chosen template; the ones on the board already are left out, one for other types is {@code 400}. */
    @Transactional
    public ImportResponse importTemplates(String eventId, List<String> templateIds, UserDetailsImpl user) {
        ClubEvent event = access.organized(eventId, user);
        Set<String> chosen = new LinkedHashSet<>(templateIds);
        List<MaintenanceTemplate> found = templates.findAllByIdInAndScope(chosen, BoardScope.EVENT);
        if (found.size() != chosen.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown template");
        }
        if (found.stream().anyMatch(template -> !template.appliesTo(event))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Template is for other types of activities");
        }
        Set<String> present = tasks.findAllByEventIdOrderByTitleAscIdAsc(eventId).stream().filter(task -> task.getTemplate() != null)
                .map(task -> task.getTemplate().getId()).collect(Collectors.toSet());
        User actor = maintenanceAccess.currentUser(user);
        List<MaintenanceTask> created = found.stream().filter(template -> !present.contains(template.getId())).map(template -> {
            MaintenanceTask task = TaskWorkflow.fromTemplate(template, actor);
            task.setEvent(event);
            task.setLevel(null);
            return task;
        }).toList();
        if (!created.isEmpty()) {
            tasks.saveAll(created);
            templatePrerequisites.order(tasks.findAllByEventIdOrderByTitleAscIdAsc(eventId), created.stream().map(MaintenanceTask::getId).collect(Collectors.toSet()));
            touched(event);
        }
        return new ImportResponse(created.size());
    }

    // --- shared

    private TaskDetail change(String eventId, String id, UserDetailsImpl user, BiConsumer<MaintenanceTask, User> action) {
        ClubEvent event = access.organized(eventId, user);
        MaintenanceTask task = find(eventId, id);
        action.accept(task, maintenanceAccess.currentUser(user));
        return changed(event, tasks.saveAndFlush(task), user);
    }

    private TaskDetail changed(ClubEvent event, MaintenanceTask task, UserDetailsImpl user) {
        touched(event);
        return workflow.detail(task, user);
    }

    private void touched(ClubEvent event) {
        access.touch(event);
        channels.tasks(event.getId());
    }
}

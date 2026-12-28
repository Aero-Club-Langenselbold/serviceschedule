package de.ct.manager.schedule.maintenance;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskDetail;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskSummary;
import de.ct.manager.schedule.maintenance.MaintenanceMaterialService.Target;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.ModuleAccess;
import de.ct.manager.schedule.logbook.LogbookChangeAction;
import de.ct.manager.schedule.logbook.LogbookChanges;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import lombok.extern.slf4j.Slf4j;

/**
 * The tasks of aircraft and other equipment, never the ones of events ({@code 404}). Every signed in user works on them
 * (start, finish, checklist, notes: {@link TaskWorkflow}), maintenance administrators create, edit and delete them, set
 * their order ({@link TaskPrerequisites}) and sign them off. Material of the inventory used for a task is recorded on it
 * ({@link MaintenanceMaterialService}).
 */
@Service
@Slf4j
public class MaintenanceTaskService {

    private final MaintenanceTaskRepository taskRepository;
    private final MaintenanceDefectRepository defectRepository;
    private final MaintenanceAircraftService aircraftService;
    private final MaintenanceWorkshopService workshopService;
    private final MaintenanceMaterialService materialService;
    private final MaintenanceAccess access;
    private final ModuleAccess modules;
    private final MaintenanceTaskCategoryService categoryService;
    private final LogbookChanges logbookChanges;
    private final TaskWorkflow workflow;

    public MaintenanceTaskService(MaintenanceTaskRepository taskRepository, MaintenanceDefectRepository defectRepository,
            MaintenanceAircraftService aircraftService, MaintenanceWorkshopService workshopService, MaintenanceMaterialService materialService,
            MaintenanceAccess access,
            ModuleAccess modules, MaintenanceTaskCategoryService categoryService, LogbookChanges logbookChanges,
            TaskWorkflow workflow) {
        this.workflow = workflow;
        this.categoryService = categoryService;
        this.logbookChanges = logbookChanges;
        this.taskRepository = taskRepository;
        this.defectRepository = defectRepository;
        this.aircraftService = aircraftService;
        this.workshopService = workshopService;
        this.materialService = materialService;
        this.access = access;
        this.modules = modules;
    }

    // --- reading

    /** The board of a workshop visit of the aircraft, or without workshopId the board without period. */
    @Transactional(readOnly = true)
    public List<TaskSummary> getTasks(String aircraftId, String workshopId) {
        MaintenanceAircraft aircraft = aircraftService.find(aircraftId);
        return workflow.summaries(taskRepository.findBoard(aircraft, workshopService.resolve(aircraft, workshopId)));
    }

    @Transactional(readOnly = true)
    public TaskDetail getTask(String id, UserDetailsImpl currentUser) {
        return workflow.detail(find(id), currentUser);
    }

    // --- administration

    @Transactional
    public TaskDetail create(String aircraftId, TaskRequest request, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = aircraftService.find(aircraftId);
        User actor = access.currentUser(currentUser);

        MaintenanceTask task = new MaintenanceTask();
        task.setAircraft(aircraft);
        apply(task, request);
        MaintenanceTask saved = workflow.create(task, request.prerequisiteIds(), actor);
        log.info("User {} created task {} on {}", currentUser.getUsername(), saved.getTitle(), aircraft.getRegistration());
        return toDetail(saved, currentUser);
    }

    /**
     * A new task on the same board (aircraft and workshop visit) with title, description, documents, level, duration, deadline,
     * prerequisites and the steps of the checklist of the original. It starts open with no step ticked, without notes, material, sign-off
     * and defect (a defect is resolved by one task only) and is not counted as created from a template.
     * Signed off tasks may be duplicated too: the original is only read.
     */
    @Transactional
    public TaskDetail duplicate(String id, String title, UserDetailsImpl currentUser) {
        MaintenanceTask original = find(id);
        User actor = access.currentUser(currentUser);

        MaintenanceTask saved = workflow.duplicate(original, title, actor);
        log.info("User {} duplicated task {} on {}", currentUser.getUsername(), original.getTitle(), original.getAircraft().getRegistration());
        return toDetail(saved, currentUser);
    }

    @Transactional
    public TaskDetail update(String id, TaskRequest request, UserDetailsImpl currentUser) {
        MaintenanceTask task = findUnlocked(id);
        User actor = access.currentUser(currentUser);
        apply(task, request);
        workflow.update(task, request.prerequisiteIds(), actor);
        return toDetail(taskRepository.save(task), currentUser);
    }

    /** The material of the task goes back into the stock, the tasks after it no longer wait for it. */
    @Transactional
    public void delete(String id, UserDetailsImpl currentUser) {
        MaintenanceTask task = find(id);
        User actor = access.currentUser(currentUser);
        // the task, its checklist and history go: what it was stays in the logbook of the aircraft
        List<LogbookChanges.Line> lines = new ArrayList<>();
        if (task.getDescription() != null && !task.getDescription().isBlank()) {
            lines.add(LogbookChanges.Line.removed(LogbookChanges.DESCRIPTION, task.getDescription()));
        }
        lines.add(LogbookChanges.Line.removed(LogbookChanges.STATUS, task.getStatus().name()));
        task.getChecklist().forEach(item -> lines.add(new LogbookChanges.Line(LogbookChanges.ITEM, item.getText(), item.isDone() ? "DONE" : null)));
        logbookChanges.record(task.getAircraft(), LogbookChangeAction.TASK_DELETED, task.getTitle(), lines, actor);
        materialService.removeAll(Target.of(task), actor);
        workflow.delete(task);
        log.info("User {} deleted task {}", currentUser.getUsername(), task.getTitle());
    }

    // --- status

    @Transactional
    public TaskDetail start(String id, UserDetailsImpl currentUser) {
        return change(id, currentUser, workflow::start);
    }

    @Transactional
    public TaskDetail reset(String id, UserDetailsImpl currentUser) {
        return change(id, currentUser, workflow::reset);
    }

    @Transactional
    public TaskDetail finish(String id, UserDetailsImpl currentUser) {
        return change(id, currentUser, workflow::finish);
    }

    @Transactional
    public TaskDetail reopen(String id, UserDetailsImpl currentUser) {
        return change(id, currentUser, workflow::reopen);
    }

    @Transactional
    public TaskDetail moveTo(String id, TaskStatus target, UserDetailsImpl currentUser) {
        return change(id, currentUser, (task, actor) -> workflow.moveTo(task, target, actor));
    }

    @Transactional
    public TaskDetail sign(String id, UserDetailsImpl currentUser) {
        MaintenanceTask task = findUnlocked(id);
        workflow.requireSignable(task);
        User actor = access.currentUser(currentUser);
        // signing off confirms the whole task, so no step can stay open (e.g. of a task finished before this rule)
        TaskWorkflow.completeChecklist(task, actor);
        task.setSignedBy(actor);
        task.setSignedAt(Instant.now());
        task.log(TaskHistoryAction.SIGNED, actor);
        return toDetail(taskRepository.save(task), currentUser);
    }

    @Transactional
    public TaskDetail unsign(String id, UserDetailsImpl currentUser) {
        MaintenanceTask task = find(id);
        if (!task.isSigned()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Task is not signed off");
        }
        task.setSignedBy(null);
        task.setSignedAt(null);
        task.log(TaskHistoryAction.UNSIGNED, access.currentUser(currentUser));
        return toDetail(taskRepository.save(task), currentUser);
    }

    @Transactional
    public TaskDetail toggleChecklistItem(String id, String itemId, boolean done, UserDetailsImpl currentUser) {
        return change(id, currentUser, (task, actor) -> workflow.toggleChecklistItem(task, itemId, done, actor));
    }

    // --- notes

    @Transactional
    public TaskDetail addNote(String id, String content, UserDetailsImpl currentUser) {
        return change(id, currentUser, (task, actor) -> workflow.addNote(task, content, actor));
    }

    /** Authors delete their own notes, maintenance administrators all of them. */
    @Transactional
    public TaskDetail deleteNote(String id, String noteId, UserDetailsImpl currentUser) {
        return change(id, currentUser, (task, actor) -> workflow.deleteNote(task, noteId, currentUser, actor));
    }

    // --- material

    @Transactional
    public TaskDetail addMaterial(String id, String itemId, Integer quantity, UserDetailsImpl currentUser) {
        MaintenanceTask task = findUnlocked(id);
        User actor = access.currentUser(currentUser);
        materialService.add(Target.of(task), itemId, quantity, actor);
        task.log(TaskHistoryAction.MATERIAL_ADDED, actor);
        return toDetail(taskRepository.save(task), currentUser);
    }

    /** The person who recorded the material and maintenance administrators change the quantity. */
    @Transactional
    public TaskDetail changeMaterial(String id, String materialId, int quantity, UserDetailsImpl currentUser) {
        MaintenanceTask task = findUnlocked(id);
        User actor = access.currentUser(currentUser);
        materialService.changeQuantity(Target.of(task), materialId, quantity, currentUser, actor);
        task.log(TaskHistoryAction.MATERIAL_CHANGED, actor);
        return toDetail(taskRepository.save(task), currentUser);
    }

    /** The person who recorded the material and maintenance administrators remove it; it goes back into the stock. */
    @Transactional
    public TaskDetail removeMaterial(String id, String materialId, UserDetailsImpl currentUser) {
        MaintenanceTask task = findUnlocked(id);
        User actor = access.currentUser(currentUser);
        materialService.remove(Target.of(task), materialId, currentUser, actor);
        task.log(TaskHistoryAction.MATERIAL_REMOVED, actor);
        return toDetail(taskRepository.save(task), currentUser);
    }

    // --- helpers

    private TaskDetail change(String id, UserDetailsImpl currentUser, BiConsumer<MaintenanceTask, User> change) {
        MaintenanceTask task = findUnlocked(id);
        change.accept(task, access.currentUser(currentUser));
        return toDetail(taskRepository.save(task), currentUser);
    }

    private void apply(MaintenanceTask task, TaskRequest request) {
        TaskWorkflow.apply(task, request.title(), request.description(), request.documents(), request.durationMinutes(), request.deadline(), request.checklist());
        task.setLevel(request.level());
        task.setWorkshopSlot(workshopService.resolve(task.getAircraft(), request.workshopId()));
        task.setDefect(resolveDefect(task, request.defectId()));
        task.setTaskCategory(categoryService.resolve(BoardScope.EQUIPMENT, request.taskCategoryId()));
    }

    /** A task resolves at most one defect of its own aircraft, and a defect is resolved by at most one task. */
    private MaintenanceDefect resolveDefect(MaintenanceTask task, String defectId) {
        if (defectId == null || defectId.isBlank()) {
            return null;
        }
        if (task.getDefect() == null || !task.getDefect().getId().equals(defectId)) {
            modules.requireForReference(ClubModule.DEFECTS);
        }
        MaintenanceDefect defect = defectRepository.findById(defectId).orElseThrow(() -> MaintenanceAccess.notFound("Defect"));
        if (!defect.getAircraft().getId().equals(task.getAircraft().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Defect belongs to another aircraft");
        }
        Optional<MaintenanceTask> linked = taskRepository.findByDefect(defect);
        if (linked.isPresent() && !linked.get().getId().equals(task.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Defect is already linked to another task");
        }
        return defect;
    }

    private MaintenanceTask find(String id) {
        return taskRepository.findByIdAndAircraftIsNotNull(id).orElseThrow(() -> MaintenanceAccess.notFound("Task"));
    }

    private MaintenanceTask findUnlocked(String id) {
        MaintenanceTask task = find(id);
        if (task.isSigned()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Task is signed off and locked");
        }
        return task;
    }

    private TaskDetail toDetail(MaintenanceTask task, UserDetailsImpl currentUser) {
        return workflow.detail(task, currentUser);
    }
}

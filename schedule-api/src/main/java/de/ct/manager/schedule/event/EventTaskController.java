package de.ct.manager.schedule.event;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.event.EventTaskDtos.EventTaskRequest;
import de.ct.manager.schedule.event.EventTaskDtos.EventTemplateImportRequest;
import de.ct.manager.schedule.event.EventTaskDtos.EventTemplateRequest;
import de.ct.manager.schedule.event.EventTaskDtos.EventTemplateResponse;
import de.ct.manager.schedule.maintenance.BoardScope;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.ChecklistToggleRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DuplicateRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.ImportResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.NoteRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskCategoryOrderRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskCategoryRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskCategoryResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskDetail;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskStatusRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskSummary;
import de.ct.manager.schedule.maintenance.MaintenanceTaskCategoryService;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.validation.Valid;

/**
 * The board of an activity, its templates and task categories. The paths of a task are the ones of the maintenance below the
 * event, so the UI uses the same components. {@link EventTaskService} lets only who organizes the activity in.
 */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/events")
@RequiresModule(ClubModule.EVENTS)
@PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_EVENT_MANAGE')")
public class EventTaskController {

    private final EventTaskService tasks;
    private final EventTemplateService templates;
    private final MaintenanceTaskCategoryService categories;

    EventTaskController(EventTaskService tasks, EventTemplateService templates, MaintenanceTaskCategoryService categories) {
        this.tasks = tasks;
        this.templates = templates;
        this.categories = categories;
    }

    @GetMapping("/{eventId}/tasks")
    public List<TaskSummary> tasks(@PathVariable String eventId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.list(eventId, currentUser);
    }

    @PostMapping("/{eventId}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskDetail create(@PathVariable String eventId, @Valid @RequestBody EventTaskRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.create(eventId, request, currentUser);
    }

    @GetMapping("/{eventId}/tasks/{id}")
    public TaskDetail task(@PathVariable String eventId, @PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.get(eventId, id, currentUser);
    }

    @PutMapping("/{eventId}/tasks/{id}")
    public TaskDetail update(@PathVariable String eventId, @PathVariable String id, @Valid @RequestBody EventTaskRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.update(eventId, id, request, currentUser);
    }

    @DeleteMapping("/{eventId}/tasks/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String eventId, @PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        tasks.delete(eventId, id, currentUser);
    }

    @PostMapping("/{eventId}/tasks/{id}/duplicate")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskDetail duplicate(@PathVariable String eventId, @PathVariable String id, @Valid @RequestBody(required = false) DuplicateRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.duplicate(eventId, id, request == null ? null : request.nameOr(null), currentUser);
    }

    @PostMapping("/{eventId}/tasks/{id}/start")
    public TaskDetail start(@PathVariable String eventId, @PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.start(eventId, id, currentUser);
    }

    @PostMapping("/{eventId}/tasks/{id}/reset")
    public TaskDetail reset(@PathVariable String eventId, @PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.reset(eventId, id, currentUser);
    }

    @PostMapping("/{eventId}/tasks/{id}/finish")
    public TaskDetail finish(@PathVariable String eventId, @PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.finish(eventId, id, currentUser);
    }

    @PostMapping("/{eventId}/tasks/{id}/reopen")
    public TaskDetail reopen(@PathVariable String eventId, @PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.reopen(eventId, id, currentUser);
    }

    @PutMapping("/{eventId}/tasks/{id}/status")
    public TaskDetail moveTo(@PathVariable String eventId, @PathVariable String id, @Valid @RequestBody TaskStatusRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.moveTo(eventId, id, request.status(), currentUser);
    }

    @PutMapping("/{eventId}/tasks/{id}/checklist/{itemId}")
    public TaskDetail toggleChecklistItem(@PathVariable String eventId, @PathVariable String id, @PathVariable String itemId, @RequestBody ChecklistToggleRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.toggleChecklistItem(eventId, id, itemId, request.done(), currentUser);
    }

    @PostMapping("/{eventId}/tasks/{id}/notes")
    public TaskDetail addNote(@PathVariable String eventId, @PathVariable String id, @Valid @RequestBody NoteRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.addNote(eventId, id, request.content(), currentUser);
    }

    @DeleteMapping("/{eventId}/tasks/{id}/notes/{noteId}")
    public TaskDetail deleteNote(@PathVariable String eventId, @PathVariable String id, @PathVariable String noteId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.deleteNote(eventId, id, noteId, currentUser);
    }

    // --- templates

    /** The ones that fit the activity. */
    @GetMapping("/{eventId}/task-templates")
    public List<EventTemplateResponse> templatesFor(@PathVariable String eventId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return templates.listFor(eventId, currentUser);
    }

    @PostMapping("/{eventId}/import-templates")
    public ImportResponse importTemplates(@PathVariable String eventId, @Valid @RequestBody EventTemplateImportRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return tasks.importTemplates(eventId, request.templateIds(), currentUser);
    }

    @GetMapping("/task-templates")
    @PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
    public List<EventTemplateResponse> templates() {
        return templates.list();
    }

    @PostMapping("/task-templates")
    @PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
    @ResponseStatus(HttpStatus.CREATED)
    public EventTemplateResponse createTemplate(@Valid @RequestBody EventTemplateRequest request) {
        return templates.create(request);
    }

    @PutMapping("/task-templates/{templateId}")
    @PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
    public EventTemplateResponse updateTemplate(@PathVariable String templateId, @Valid @RequestBody EventTemplateRequest request) {
        return templates.update(templateId, request);
    }

    @DeleteMapping("/task-templates/{templateId}")
    @PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTemplate(@PathVariable String templateId) {
        templates.delete(templateId);
    }

    // --- task categories, a list of their own

    @GetMapping("/task-categories")
    public List<TaskCategoryResponse> categories() {
        return categories.getCategories(BoardScope.EVENT);
    }

    @PostMapping("/task-categories")
    @PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
    @ResponseStatus(HttpStatus.CREATED)
    public List<TaskCategoryResponse> createCategory(@Valid @RequestBody TaskCategoryRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return categories.create(BoardScope.EVENT, request.name(), request.color(), currentUser);
    }

    @PutMapping("/task-categories/order")
    @PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
    public List<TaskCategoryResponse> orderCategories(@Valid @RequestBody TaskCategoryOrderRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return categories.reorder(BoardScope.EVENT, request.ids(), currentUser);
    }

    @PutMapping("/task-categories/{categoryId}")
    @PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
    public List<TaskCategoryResponse> updateCategory(@PathVariable String categoryId, @Valid @RequestBody TaskCategoryRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return categories.update(BoardScope.EVENT, categoryId, request.name(), request.color(), currentUser);
    }

    @DeleteMapping("/task-categories/{categoryId}")
    @PreAuthorize("hasAuthority('PERMISSION_EVENT_MANAGE')")
    public List<TaskCategoryResponse> deleteCategory(@PathVariable String categoryId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return categories.delete(BoardScope.EVENT, categoryId, currentUser);
    }
}

package de.ct.manager.schedule.event;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.event.EventDtos.EventTypeRef;
import de.ct.manager.schedule.event.EventTaskDtos.EventTemplateRequest;
import de.ct.manager.schedule.event.EventTaskDtos.EventTemplateResponse;
import de.ct.manager.schedule.maintenance.BoardScope;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TemplateRef;
import de.ct.manager.schedule.maintenance.MaintenanceTask;
import de.ct.manager.schedule.maintenance.MaintenanceTaskCategoryService;
import de.ct.manager.schedule.maintenance.MaintenanceTaskRepository;
import de.ct.manager.schedule.maintenance.MaintenanceTemplate;
import de.ct.manager.schedule.maintenance.MaintenanceTemplateRepository;
import de.ct.manager.schedule.maintenance.TaskWorkflow;
import de.ct.manager.schedule.maintenance.TemplatePrerequisites;
import de.ct.manager.schedule.user.UserDetailsImpl;

/** Templates for the tasks of activities, kept by the event administrators; the ones of the maintenance are unknown here. */
@Service
public class EventTemplateService {

    private final MaintenanceTemplateRepository templates;
    private final MaintenanceTaskRepository tasks;
    private final MaintenanceTaskCategoryService categories;
    private final TemplatePrerequisites prerequisites;
    private final ClubEventTypeRepository types;
    private final EventAccess access;

    EventTemplateService(MaintenanceTemplateRepository templates, MaintenanceTaskRepository tasks, MaintenanceTaskCategoryService categories, TemplatePrerequisites prerequisites,
            ClubEventTypeRepository types, EventAccess access) {
        this.templates = templates;
        this.tasks = tasks;
        this.categories = categories;
        this.prerequisites = prerequisites;
        this.types = types;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public List<EventTemplateResponse> list() {
        Map<String, List<TemplateRef>> before = prerequisites.all();
        return templates.findAllByScopeOrderByLevelAscTitleAscIdAsc(BoardScope.EVENT).stream().map(template -> toResponse(template, before)).toList();
    }

    /** The ones its organizers can take over: for the type of the activity or for every type. */
    @Transactional(readOnly = true)
    public List<EventTemplateResponse> listFor(String eventId, UserDetailsImpl user) {
        ClubEvent event = access.organized(eventId, user);
        Map<String, List<TemplateRef>> before = prerequisites.all();
        return templates.findAllByScopeOrderByLevelAscTitleAscIdAsc(BoardScope.EVENT).stream().filter(template -> template.appliesTo(event))
                .map(template -> toResponse(template, before)).toList();
    }

    @Transactional
    public EventTemplateResponse create(EventTemplateRequest request) {
        MaintenanceTemplate template = new MaintenanceTemplate();
        template.setScope(BoardScope.EVENT);
        template.setCategory(null);
        template.setLevel(null);
        return save(template, request);
    }

    @Transactional
    public EventTemplateResponse update(String id, EventTemplateRequest request) {
        return save(find(id), request);
    }

    /** Tasks created from it are kept with its documents. */
    @Transactional
    public void delete(String id) {
        MaintenanceTemplate template = find(id);
        tasks.findAllByTemplate(template).forEach(MaintenanceTask::leaveTemplate);
        prerequisites.removeAll(template);
        templates.delete(template);
    }

    private MaintenanceTemplate find(String id) {
        return templates.findByIdAndScope(id, BoardScope.EVENT).orElseThrow(() -> MaintenanceAccess.notFound("Template"));
    }

    private EventTemplateResponse save(MaintenanceTemplate template, EventTemplateRequest request) {
        template.setTitle(request.title().strip());
        template.setDescription(TaskWorkflow.blankToNull(request.description()));
        TaskWorkflow.replaceDocuments(template.getDocuments(), request.documents());
        template.setDurationMinutes(request.durationMinutes());
        template.setTaskCategory(categories.resolve(BoardScope.EVENT, request.taskCategoryId()));
        Set<String> typeIds = request.typeIds() == null ? Set.of() : request.typeIds();
        List<ClubEventType> chosen = types.findAllById(typeIds);
        if (chosen.size() != typeIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown type");
        }
        template.getEventTypes().clear();
        template.getEventTypes().addAll(chosen);
        template.getChecklist().clear();
        template.getChecklist().addAll(TaskWorkflow.cleanChecklist(request.checklist()));
        MaintenanceTemplate saved = templates.save(template);
        prerequisites.replace(saved, request.prerequisiteIds());
        return toResponse(saved, prerequisites.all());
    }

    private static EventTemplateResponse toResponse(MaintenanceTemplate template, Map<String, List<TemplateRef>> before) {
        return new EventTemplateResponse(template.getId(), template.getTitle(), template.getDescription(), TaskWorkflow.documents(template.getDocuments()), template.getDurationMinutes(),
                template.getEventTypes().stream().sorted(Comparator.comparingInt(ClubEventType::getPosition)).map(type -> new EventTypeRef(type.getId(), type.getName()))
                        .collect(Collectors.toList()),
                new ArrayList<>(template.getChecklist()), MaintenanceTaskCategoryService.ref(template.getTaskCategory()), before.getOrDefault(template.getId(), List.of()));
    }
}

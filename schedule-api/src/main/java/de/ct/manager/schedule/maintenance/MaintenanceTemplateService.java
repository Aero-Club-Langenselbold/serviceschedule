package de.ct.manager.schedule.maintenance;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.TemplateRef;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TemplateRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TemplateResponse;
import de.ct.manager.schedule.user.UserDetailsImpl;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class MaintenanceTemplateService {

    private final MaintenanceTemplateRepository templateRepository;
    private final MaintenanceTaskRepository taskRepository;
    private final MaintenanceTaskCategoryService categoryService;
    private final TemplatePrerequisites prerequisites;

    public MaintenanceTemplateService(MaintenanceTemplateRepository templateRepository, MaintenanceTaskRepository taskRepository,
            MaintenanceTaskCategoryService categoryService, TemplatePrerequisites prerequisites) {
        this.prerequisites = prerequisites;
        this.templateRepository = templateRepository;
        this.taskRepository = taskRepository;
        this.categoryService = categoryService;
    }

    @Transactional(readOnly = true)
    public List<TemplateResponse> getTemplates() {
        Map<String, List<TemplateRef>> before = prerequisites.all();
        return templateRepository.findAllByOrderByLevelAscTitleAsc().stream().map(template -> toResponse(template, before)).toList();
    }

    @Transactional
    public TemplateResponse create(TemplateRequest request, UserDetailsImpl currentUser) {
        MaintenanceTemplate template = new MaintenanceTemplate();
        apply(template, request);
        MaintenanceTemplate saved = templateRepository.save(template);
        prerequisites.replace(saved, request.prerequisiteIds());
        log.info("User {} created template {}", currentUser.getUsername(), saved.getTitle());
        return toResponse(saved, prerequisites.all());
    }

    /** Existing tasks stay as they are, except for the documents: they always show the current ones of their template. */
    @Transactional
    public TemplateResponse update(String id, TemplateRequest request, UserDetailsImpl currentUser) {
        MaintenanceTemplate template = find(id);
        apply(template, request);
        prerequisites.replace(template, request.prerequisiteIds());
        log.info("User {} updated template {}", currentUser.getUsername(), template.getTitle());
        return toResponse(templateRepository.save(template), prerequisites.all());
    }

    /** Tasks created from the template are kept with its documents, they only lose the link. */
    @Transactional
    public void delete(String id, UserDetailsImpl currentUser) {
        MaintenanceTemplate template = find(id);
        for (MaintenanceTask task : taskRepository.findAllByTemplate(template)) {
            List<DocumentLink> documents = task.allDocuments().stream().map(link -> new DocumentLink(link.getTitle(), link.getUrl())).toList();
            task.getDocuments().clear();
            task.getDocuments().addAll(documents);
            task.setTemplate(null);
        }
        prerequisites.removeAll(template);
        templateRepository.delete(template);
        log.info("User {} deleted template {}", currentUser.getUsername(), template.getTitle());
    }

    private MaintenanceTemplate find(String id) {
        return templateRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Template"));
    }

    private void apply(MaintenanceTemplate template, TemplateRequest request) {
        template.setTitle(request.title().strip());
        template.setDescription(MaintenanceTaskService.blankToNull(request.description()));
        MaintenanceTaskService.replaceDocuments(template.getDocuments(), request.documents());
        template.setLevel(request.level());
        template.setDurationMinutes(request.durationMinutes());
        template.setCategory(request.category());
        template.setTaskCategory(categoryService.resolve(request.taskCategoryId()));

        Set<String> types = request.aircraftTypes() == null ? Set.of()
                : request.aircraftTypes().stream().map(String::strip).collect(Collectors.toSet());
        template.getAircraftTypes().clear();
        template.getAircraftTypes().addAll(new HashSet<>(types));

        template.getChecklist().clear();
        template.getChecklist().addAll(MaintenanceTaskService.cleanChecklist(request.checklist()));
    }

    private static TemplateResponse toResponse(MaintenanceTemplate template, Map<String, List<TemplateRef>> before) {
        return new TemplateResponse(template.getId(), template.getTitle(), template.getDescription(), MaintenanceTaskService.documents(template.getDocuments()), template.getLevel(),
                template.getDurationMinutes(), template.getCategory(), template.getAircraftTypes().stream().sorted().toList(), new ArrayList<>(template.getChecklist()),
                MaintenanceTaskCategoryService.ref(template.getTaskCategory()), before.getOrDefault(template.getId(), List.of()));
    }
}

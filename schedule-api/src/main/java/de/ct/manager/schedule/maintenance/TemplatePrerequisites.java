package de.ct.manager.schedule.maintenance;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.TemplateRef;
import de.ct.manager.schedule.maintenance.TaskPrerequisites.Order;

/** The order of templates. It only shapes the tasks when they are created, their own order is in {@link TaskPrerequisites}. */
@Component
class TemplatePrerequisites {

    private final MaintenanceTemplatePrerequisiteRepository repository;
    private final MaintenanceTemplateRepository templateRepository;
    private final MaintenanceTaskRepository taskRepository;
    private final TaskPrerequisites taskPrerequisites;

    TemplatePrerequisites(MaintenanceTemplatePrerequisiteRepository repository, MaintenanceTemplateRepository templateRepository,
            MaintenanceTaskRepository taskRepository, TaskPrerequisites taskPrerequisites) {
        this.repository = repository;
        this.templateRepository = templateRepository;
        this.taskRepository = taskRepository;
        this.taskPrerequisites = taskPrerequisites;
    }

    /** By the id of the template; templates without prerequisites are missing. */
    Map<String, List<TemplateRef>> all() {
        return repository.findAllOrdered().stream().collect(Collectors.groupingBy(link -> link.getTemplate().getId(),
                Collectors.mapping(link -> new TemplateRef(link.getPrerequisite().getId(), link.getPrerequisite().getTitle()), Collectors.toList())));
    }

    /** Replaces the prerequisites of a saved template, null keeps them. Unknown ones and a circle are {@code 400}. */
    void replace(MaintenanceTemplate template, Set<String> requestedIds) {
        if (requestedIds == null) {
            return;
        }
        List<MaintenanceTemplate> prerequisites = templateRepository.findAllById(requestedIds);
        if (prerequisites.size() != requestedIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown prerequisite");
        }
        List<MaintenanceTemplatePrerequisite> links = repository.findAllOrdered();
        if (TaskPrerequisites.waitsFor(requestedIds, template.getId(), before(links))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Prerequisites wait for the template itself");
        }

        Set<String> kept = new HashSet<>();
        for (MaintenanceTemplatePrerequisite link : links) {
            if (link.getTemplate().getId().equals(template.getId())) {
                if (requestedIds.contains(link.getPrerequisite().getId())) {
                    kept.add(link.getPrerequisite().getId());
                } else {
                    repository.delete(link);
                }
            }
        }
        for (MaintenanceTemplate prerequisite : prerequisites) {
            if (!kept.contains(prerequisite.getId())) {
                MaintenanceTemplatePrerequisite link = new MaintenanceTemplatePrerequisite();
                link.setTemplate(template);
                link.setPrerequisite(prerequisite);
                repository.save(link);
            }
        }
    }

    /** Before the template is deleted. */
    void removeAll(MaintenanceTemplate template) {
        repository.deleteAll(repository.findAllOf(template));
        repository.flush();
    }

    /**
     * Gives tasks just created from templates the order of their templates, together with the tasks of templates that are on
     * the board already. Of those only open ones start to wait for a new task: what has been started is not held afterwards.
     */
    void order(MaintenanceAircraft aircraft, MaintenanceWorkshopSlot slot, Set<String> createdIds) {
        List<MaintenanceTask> board = (slot == null
                ? taskRepository.findAllByAircraftAndWorkshopSlotIsNullOrderByLevelAscTitleAsc(aircraft)
                : taskRepository.findAllByWorkshopSlotOrderByLevelAscTitleAsc(slot))
                .stream().filter(task -> task.getTemplate() != null).toList();
        Map<String, List<MaintenanceTask>> byTemplate = board.stream().collect(Collectors.groupingBy(task -> task.getTemplate().getId()));
        Map<String, List<String>> before = before(repository.findAllOrdered());

        List<Order> orders = new ArrayList<>();
        for (MaintenanceTask task : board) {
            boolean created = createdIds.contains(task.getId());
            if (!created && task.getStatus() != TaskStatus.OPEN) {
                continue;
            }
            for (String templateId : nearest(task.getTemplate().getId(), before, byTemplate.keySet())) {
                byTemplate.get(templateId).stream().filter(other -> created || createdIds.contains(other.getId()))
                        .forEach(other -> orders.add(new Order(task, other)));
            }
        }
        taskPrerequisites.add(aircraft, orders);
    }

    /** The closest prerequisites that are on the board: for one that is not there the ones before it count. */
    private static Set<String> nearest(String templateId, Map<String, List<String>> before, Set<String> present) {
        Set<String> result = new LinkedHashSet<>();
        Set<String> seen = new HashSet<>();
        Deque<String> open = new ArrayDeque<>(before.getOrDefault(templateId, List.of()));
        while (!open.isEmpty()) {
            String id = open.pop();
            if (present.contains(id)) {
                result.add(id);
            } else if (seen.add(id)) {
                open.addAll(before.getOrDefault(id, List.of()));
            }
        }
        return result;
    }

    private static Map<String, List<String>> before(List<MaintenanceTemplatePrerequisite> links) {
        return links.stream().collect(Collectors.groupingBy(link -> link.getTemplate().getId(),
                Collectors.mapping(link -> link.getPrerequisite().getId(), Collectors.toList())));
    }
}

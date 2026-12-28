package de.ct.manager.schedule.maintenance;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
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

import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskRef;

/**
 * The order of tasks. While a prerequisite of a task is not done, the task is blocked: it can go back, but not forward
 * (start, tick a step, finish, sign off). Reopening a prerequisite blocks the tasks after it again, whatever their status.
 */
@Component
public class TaskPrerequisites {

    private final MaintenanceTaskPrerequisiteRepository repository;
    private final MaintenanceTaskRepository taskRepository;

    TaskPrerequisites(MaintenanceTaskPrerequisiteRepository repository, MaintenanceTaskRepository taskRepository) {
        this.repository = repository;
        this.taskRepository = taskRepository;
    }

    List<TaskRef> of(MaintenanceTask task) {
        return repository.findAllByTask(task).stream().map(TaskPrerequisites::ref).toList();
    }

    /** By the id of the task; tasks without prerequisites are missing. Never call it with an empty list. */
    Map<String, List<TaskRef>> of(Collection<MaintenanceTask> tasks) {
        return repository.findAllByTasks(tasks).stream()
                .collect(Collectors.groupingBy(link -> link.getTask().getId(), Collectors.mapping(TaskPrerequisites::ref, Collectors.toList())));
    }

    /** {@code 409} while something that has to be done before the task is not done. */
    void requireDone(MaintenanceTask task) {
        if (repository.findAllByTask(task).stream().anyMatch(link -> link.getPrerequisite().getStatus() != TaskStatus.DONE)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Task has prerequisites that are not done");
        }
    }

    /**
     * Replaces the prerequisites of a saved task, null keeps them. Only other tasks of the same aircraft or event, and none that has to
     * wait for the task itself (also over several tasks): {@code 400}, nobody could ever start either of them.
     */
    void replace(MaintenanceTask task, Set<String> requestedIds) {
        if (requestedIds == null) {
            return;
        }
        Set<String> ids = new LinkedHashSet<>(requestedIds);
        List<MaintenanceTask> prerequisites = taskRepository.findAllById(ids);
        if (prerequisites.size() != ids.size()) {
            throw badRequest("Unknown prerequisite");
        }
        if (prerequisites.stream().anyMatch(other -> !isOnSameBoard(other, task))) {
            throw badRequest("Prerequisite belongs to another aircraft or event");
        }
        List<MaintenanceTaskPrerequisite> links = linksOfBoard(task);
        if (waitsFor(ids, task.getId(), before(links))) {
            throw badRequest("Prerequisites wait for the task itself");
        }

        Set<String> kept = new HashSet<>();
        for (MaintenanceTaskPrerequisite link : links) {
            if (link.getTask().getId().equals(task.getId())) {
                if (ids.contains(link.getPrerequisite().getId())) {
                    kept.add(link.getPrerequisite().getId());
                } else {
                    repository.delete(link);
                }
            }
        }
        for (MaintenanceTask prerequisite : prerequisites) {
            if (!kept.contains(prerequisite.getId())) {
                save(task, prerequisite);
            }
        }
    }

    private static boolean isOnSameBoard(MaintenanceTask one, MaintenanceTask other) {
        return one.getAircraft() != null ? other.getAircraft() != null && one.getAircraft().getId().equals(other.getAircraft().getId())
                : other.getEvent() != null && one.getEvent().getId().equals(other.getEvent().getId());
    }

    private List<MaintenanceTaskPrerequisite> linksOfBoard(MaintenanceTask task) {
        return task.getAircraft() != null ? repository.findAllByAircraft(task.getAircraft()) : repository.findAllByEvent(task.getEvent());
    }

    /** One task after another one. */
    record Order(MaintenanceTask task, MaintenanceTask prerequisite) {
    }

    /** Adds to the order of tasks of one aircraft or event; what is there already or would run in a circle with it is left out. */
    void add(List<Order> orders) {
        if (orders.isEmpty()) {
            return;
        }
        Map<String, List<String>> before = before(linksOfBoard(orders.getFirst().task()));
        for (Order order : orders) {
            String taskId = order.task().getId();
            String prerequisiteId = order.prerequisite().getId();
            List<String> existing = before.computeIfAbsent(taskId, id -> new ArrayList<>());
            if (!existing.contains(prerequisiteId) && !waitsFor(Set.of(prerequisiteId), taskId, before)) {
                existing.add(prerequisiteId);
                save(order.task(), order.prerequisite());
            }
        }
    }

    private void save(MaintenanceTask task, MaintenanceTask prerequisite) {
        MaintenanceTaskPrerequisite link = new MaintenanceTaskPrerequisite();
        link.setTask(task);
        link.setPrerequisite(prerequisite);
        repository.save(link);
    }

    /** Before the task is deleted: the tasks after it no longer wait for it. */
    void removeAll(MaintenanceTask task) {
        repository.deleteAll(repository.findAllOf(task));
        repository.flush();
    }

    /** The ids of the prerequisites by the id of the task. */
    private static Map<String, List<String>> before(List<MaintenanceTaskPrerequisite> links) {
        return links.stream().collect(Collectors.groupingBy(link -> link.getTask().getId(),
                Collectors.mapping(link -> link.getPrerequisite().getId(), Collectors.toCollection(ArrayList::new))));
    }

    /** Whether one of the tasks (or templates) is the given one or has to wait for it. */
    static boolean waitsFor(Set<String> ids, String taskId, Map<String, List<String>> before) {
        Deque<String> open = new ArrayDeque<>(ids);
        Set<String> seen = new HashSet<>();
        while (!open.isEmpty()) {
            String id = open.pop();
            if (id.equals(taskId)) {
                return true;
            }
            if (seen.add(id)) {
                open.addAll(before.getOrDefault(id, List.of()));
            }
        }
        return false;
    }

    private static TaskRef ref(MaintenanceTaskPrerequisite link) {
        MaintenanceTask prerequisite = link.getPrerequisite();
        return new TaskRef(prerequisite.getId(), prerequisite.getTitle(), prerequisite.getStatus());
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}

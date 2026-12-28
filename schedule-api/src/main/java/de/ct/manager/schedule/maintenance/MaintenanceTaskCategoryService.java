package de.ct.manager.schedule.maintenance;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskCategoryRef;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskCategoryResponse;
import de.ct.manager.schedule.maintenance.MaintenanceTaskCategoryRepository.Usage;
import de.ct.manager.schedule.user.UserDetailsImpl;
import lombok.extern.slf4j.Slf4j;

/**
 * Categories of tasks, one list for the equipment and one for the events ({@link BoardScope}; a category of the other list is
 * unknown). Every member reads them (filter of the board), the administrators of the area keep the list: names are unique ignoring case ({@code 409}), deleting one only removes it from tasks and templates.
 */
@Service
@Slf4j
public class MaintenanceTaskCategoryService {

    private final MaintenanceTaskCategoryRepository categoryRepository;

    public MaintenanceTaskCategoryService(MaintenanceTaskCategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public List<TaskCategoryResponse> getCategories(BoardScope scope) {
        Map<String, Long> tasks = totals(categoryRepository.countTasks());
        Map<String, Long> templates = totals(categoryRepository.countTemplates());
        return categoryRepository.findAllByScopeOrderByPositionAscNameAsc(scope).stream()
                .map(category -> new TaskCategoryResponse(category.getId(), category.getName(), category.getColor(), category.getPosition(),
                        tasks.getOrDefault(category.getId(), 0L), templates.getOrDefault(category.getId(), 0L)))
                .toList();
    }

    @Transactional
    public List<TaskCategoryResponse> create(BoardScope scope, String name, TaskCategoryColor color, UserDetailsImpl currentUser) {
        List<MaintenanceTaskCategory> all = categoryRepository.findAllByScopeOrderByPositionAscNameAsc(scope);
        MaintenanceTaskCategory category = new MaintenanceTaskCategory();
        category.setScope(scope);
        category.setName(requireUniqueName(all, name, null));
        category.setColor(color != null ? color : leastUsedColor(all));
        category.setPosition(all.stream().mapToInt(MaintenanceTaskCategory::getPosition).max().orElse(-1) + 1);
        categoryRepository.save(category);
        log.info("User {} created task category {}", currentUser.getUsername(), category.getName());
        return getCategories(scope);
    }

    @Transactional
    /** Name and colour; colour null keeps it. */
    public List<TaskCategoryResponse> update(BoardScope scope, String id, String name, TaskCategoryColor color, UserDetailsImpl currentUser) {
        MaintenanceTaskCategory category = find(scope, id);
        category.setName(requireUniqueName(categoryRepository.findAllByScopeOrderByPositionAscNameAsc(scope), name, id));
        if (color != null) {
            category.setColor(color);
        }
        categoryRepository.saveAndFlush(category);
        log.info("User {} changed task category {}", currentUser.getUsername(), category.getName());
        return getCategories(scope);
    }

    /** ids has to name every category exactly once. */
    @Transactional
    public List<TaskCategoryResponse> reorder(BoardScope scope, List<String> ids, UserDetailsImpl currentUser) {
        Map<String, MaintenanceTaskCategory> all = categoryRepository.findAllByScopeOrderByPositionAscNameAsc(scope).stream()
                .collect(Collectors.toMap(MaintenanceTaskCategory::getId, Function.identity()));
        if (ids.size() != all.size() || !new HashSet<>(ids).equals(all.keySet())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The order has to contain every category exactly once");
        }
        for (int position = 0; position < ids.size(); position++) {
            all.get(ids.get(position)).setPosition(position);
        }
        categoryRepository.saveAllAndFlush(all.values());
        log.info("User {} reordered the task categories", currentUser.getUsername());
        return getCategories(scope);
    }

    /** Tasks and templates of the category keep everything else and are without category afterwards. */
    @Transactional
    public List<TaskCategoryResponse> delete(BoardScope scope, String id, UserDetailsImpl currentUser) {
        MaintenanceTaskCategory category = find(scope, id);
        categoryRepository.unlinkTasks(category);
        categoryRepository.unlinkTemplates(category);
        categoryRepository.delete(categoryRepository.findById(id).orElseThrow());
        categoryRepository.flush();
        log.info("User {} deleted task category {}", currentUser.getUsername(), category.getName());
        return getCategories(scope);
    }

    /** The category a task or template names: null or blank = none, an unknown one (also of another club) {@code 400}. */
    public MaintenanceTaskCategory resolve(BoardScope scope, String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        return categoryRepository.findByIdAndScope(id, scope)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown task category"));
    }

    public static TaskCategoryRef ref(MaintenanceTaskCategory category) {
        return category == null ? null : new TaskCategoryRef(category.getId(), category.getName(), category.getColor());
    }

    private MaintenanceTaskCategory find(BoardScope scope, String id) {
        return categoryRepository.findByIdAndScope(id, scope).orElseThrow(() -> MaintenanceAccess.notFound("Task category"));
    }

    private static String requireUniqueName(List<MaintenanceTaskCategory> all, String name, String ownId) {
        String stripped = name.strip();
        if (all.stream().anyMatch(category -> !category.getId().equals(ownId) && category.getName().equalsIgnoreCase(stripped))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A task category with this name exists");
        }
        return stripped;
    }

    /** A new category without colour gets the one fewest categories have, the first of the palette among equals. */
    static TaskCategoryColor leastUsedColor(List<MaintenanceTaskCategory> all) {
        Map<TaskCategoryColor, Long> used = all.stream().collect(Collectors.groupingBy(MaintenanceTaskCategory::getColor, Collectors.counting()));
        return Arrays.stream(TaskCategoryColor.values())
                .min(Comparator.comparingLong(color -> used.getOrDefault(color, 0L)))
                .orElseThrow();
    }

    private static Map<String, Long> totals(List<Usage> usages) {
        return usages.stream().collect(Collectors.toMap(Usage::getCategoryId, Usage::getTotal));
    }
}

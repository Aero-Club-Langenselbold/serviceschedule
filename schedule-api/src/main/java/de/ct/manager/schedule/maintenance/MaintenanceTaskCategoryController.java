package de.ct.manager.schedule.maintenance;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskCategoryOrderRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskCategoryRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskCategoryResponse;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.validation.Valid;

/** Categories of maintenance tasks: every member reads them, maintenance administrators (like the templates) keep them. Every change answers the whole list. */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/maintenance/task-categories")
@RequiresModule(ClubModule.MAINTENANCE)
public class MaintenanceTaskCategoryController {

    private final MaintenanceTaskCategoryService categoryService;

    public MaintenanceTaskCategoryController(MaintenanceTaskCategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<TaskCategoryResponse>> getCategories() {
        return ResponseEntity.ok(categoryService.getCategories(BoardScope.EQUIPMENT));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")
    public ResponseEntity<List<TaskCategoryResponse>> create(@Valid @RequestBody TaskCategoryRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(categoryService.create(BoardScope.EQUIPMENT, request.name(), request.color(), currentUser));
    }

    @PutMapping("/order")
    @PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")
    public ResponseEntity<List<TaskCategoryResponse>> reorder(@Valid @RequestBody TaskCategoryOrderRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(categoryService.reorder(BoardScope.EQUIPMENT, request.ids(), currentUser));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")
    public ResponseEntity<List<TaskCategoryResponse>> update(@PathVariable String id, @Valid @RequestBody TaskCategoryRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(categoryService.update(BoardScope.EQUIPMENT, id, request.name(), request.color(), currentUser));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")
    public ResponseEntity<List<TaskCategoryResponse>> delete(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(categoryService.delete(BoardScope.EQUIPMENT, id, currentUser));
    }
}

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

import de.ct.manager.schedule.maintenance.MaintenanceDtos.DuplicateRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.InventoryHistoryResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.InventoryItemRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.InventoryItemResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.InventoryReceiptRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.StocktakingRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.StocktakingResponse;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.validation.Valid;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/maintenance/inventory")
@RequiresModule(ClubModule.INVENTORY)
public class MaintenanceInventoryController {

    private final MaintenanceInventoryService inventoryService;

    public MaintenanceInventoryController(MaintenanceInventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<InventoryItemResponse>> getItems() {
        return ResponseEntity.ok(inventoryService.getItems());
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<InventoryHistoryResponse>> getHistory(@PathVariable String id) {
        return ResponseEntity.ok(inventoryService.getHistory(id));
    }

    /** Every signed in user books goods receipts; the list changes the stock nowhere else. */
    @PostMapping("/{id}/receipt")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<InventoryItemResponse> receive(@PathVariable String id, @Valid @RequestBody InventoryReceiptRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(inventoryService.receive(id, request.quantity(), request.location(), currentUser));
    }

    /** A stocktaking: maintenance administrators correct the stock of the counted items to what they really found. */
    @PostMapping("/stocktaking")
    @PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")
    public ResponseEntity<StocktakingResponse> stocktaking(@Valid @RequestBody StocktakingRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(inventoryService.stocktaking(request.counts(), currentUser));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")
    public ResponseEntity<InventoryItemResponse> create(@Valid @RequestBody InventoryItemRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryService.create(request, currentUser));
    }

    /** A copy of the item without stock and history; the UI opens it for editing right away. */
    @PostMapping("/{id}/duplicate")
    @PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")
    public ResponseEntity<InventoryItemResponse> duplicate(@PathVariable String id, @Valid @RequestBody(required = false) DuplicateRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        String name = request == null ? null : request.nameOr(null);
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryService.duplicate(id, name, currentUser));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")
    public ResponseEntity<InventoryItemResponse> update(@PathVariable String id, @Valid @RequestBody InventoryItemRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(inventoryService.update(id, request, currentUser));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")
    public ResponseEntity<Void> delete(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        inventoryService.delete(id, currentUser);
        return ResponseEntity.noContent().build();
    }
}

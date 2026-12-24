package de.ct.manager.schedule.maintenance;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectClassificationResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectClassificationsRequest;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.validation.Valid;

/** The classifications of defects: every member chooses from them (also in kiosk sessions), maintenance administrators keep them. */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/maintenance/defect-classifications")
@RequiresModule(ClubModule.DEFECTS)
public class MaintenanceDefectClassificationController {

    private final DefectClassificationService service;

    public MaintenanceDefectClassificationController(DefectClassificationService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<DefectClassificationResponse>> list() {
        return ResponseEntity.ok(service.list());
    }

    /** Replaces the whole list in its order (see {@link DefectClassificationService#replace}). */
    @PutMapping
    @PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")
    public ResponseEntity<List<DefectClassificationResponse>> replace(@Valid @RequestBody DefectClassificationsRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(service.replace(request.classifications(), currentUser));
    }
}

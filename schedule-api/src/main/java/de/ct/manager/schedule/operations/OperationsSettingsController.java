package de.ct.manager.schedule.operations;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.operations.OperationsSettingsDtos.OperationsAccess;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RoleSettings;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RolesRequest;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.validation.Valid;

/**
 * The operations settings ("Betriebseinstellungen", operations administrators) and what a user may do in the
 * operations. Under /operations, so kiosk sessions reach {@code /operations/access}; the settings need a right, which
 * kiosk sessions never have.
 */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/operations")
@RequiresModule({ ClubModule.CHECKLISTS, ClubModule.WINCH })
@PreAuthorize("isAuthenticated()")
public class OperationsSettingsController {

    private final OperationsSettingsService settingsService;

    public OperationsSettingsController(OperationsSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    /** What the signed in user may do: run the flight operations, approve checklists, keep the settings. */
    @GetMapping("/access")
    public ResponseEntity<OperationsAccess> access(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.access(currentUser));
    }

    @GetMapping("/settings/roles")
    public ResponseEntity<RoleSettings> getRoles(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.getRoles(currentUser));
    }

    @PutMapping("/settings/roles")
    public ResponseEntity<RoleSettings> saveRoles(@Valid @RequestBody RolesRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.saveRoles(request, currentUser));
    }
}

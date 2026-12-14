package de.ct.manager.schedule.platform;

import java.util.List;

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

import de.ct.manager.schedule.platform.SuperAdminService.GrantRequest;
import de.ct.manager.schedule.platform.SuperAdminService.SuperAdmin;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.validation.Valid;

/**
 * Super administrators grant and revoke their platform role. The role is
 * not above the administrators of the club: holding it gives no rights in the club.
 */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/platform/super-admins")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class SuperAdminController {

    private final SuperAdminService superAdmins;

    public SuperAdminController(SuperAdminService superAdmins) {
        this.superAdmins = superAdmins;
    }

    @GetMapping
    public ResponseEntity<List<SuperAdmin>> list() {
        return ResponseEntity.ok(superAdmins.list());
    }

    @PostMapping
    public ResponseEntity<List<SuperAdmin>> grantTo(@Valid @RequestBody GrantRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(superAdmins.grantTo(request.username(), currentUser.getUsername()));
    }

    @PutMapping("/{userId}")
    public ResponseEntity<List<SuperAdmin>> grant(@PathVariable String userId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(superAdmins.grant(userId, currentUser.getUsername()));
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<List<SuperAdmin>> revoke(@PathVariable String userId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(superAdmins.revoke(userId, currentUser.getUsername()));
    }
}

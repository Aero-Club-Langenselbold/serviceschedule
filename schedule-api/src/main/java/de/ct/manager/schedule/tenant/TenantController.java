package de.ct.manager.schedule.tenant;

import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** The club of the session as the user interface needs it, for every member (also kiosk sessions). */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/tenant")
public class TenantController {

    private final Tenants tenants;
    private final CurrentTenant currentTenant;

    public TenantController(Tenants tenants, CurrentTenant currentTenant) {
        this.tenants = tenants;
        this.currentTenant = currentTenant;
    }

    public record TenantResponse(String id, String slug, String name, String shortName, String primaryColor, Set<ClubModule> modules) {
    }

    /** {@code 404} for a session of the platform, which has no club. */
    @GetMapping("/current")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<TenantResponse> getCurrent() {
        return ResponseEntity.ok(tenants.find(currentTenant.idOrNone())
                .map(tenant -> new TenantResponse(tenant.id(), tenant.slug(), tenant.name(), tenant.shortName(), tenant.primaryColor(), tenants.modules(tenant.id())))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No club")));
    }
}

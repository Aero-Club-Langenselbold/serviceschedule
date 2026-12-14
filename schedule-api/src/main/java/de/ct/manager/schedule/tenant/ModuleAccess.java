package de.ct.manager.schedule.tenant;

import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Which modules the current club uses; without a club none. Endpoints are closed by {@link RequiresModule}. */
@Component
public class ModuleAccess {

    private final Tenants tenants;
    private final CurrentTenant currentTenant;

    public ModuleAccess(Tenants tenants, CurrentTenant currentTenant) {
        this.tenants = tenants;
        this.currentTenant = currentTenant;
    }

    public Set<ClubModule> active() {
        return tenants.modules(currentTenant.idOrNone());
    }

    public boolean isActive(ClubModule module) {
        return active().contains(module);
    }

    /** For what a request connects with another module (material, defects): {@code 400} if the club does not use it. */
    public void requireForReference(ClubModule module) {
        if (!isActive(module)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The club does not use the module " + module);
        }
    }
}

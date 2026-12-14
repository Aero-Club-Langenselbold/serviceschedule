package de.ct.manager.schedule.platform;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.tenant.CurrentTenant;

/** What super administrators did with and in the club, for its administrators. */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/tenant/current/audit-log")
@PreAuthorize("hasRole('ADMIN')")
public class ClubAuditController {

    private static final int MAX_PAGE_SIZE = 100;

    private final PlatformAudit audit;
    private final CurrentTenant currentTenant;

    public ClubAuditController(PlatformAudit audit, CurrentTenant currentTenant) {
        this.audit = audit;
        this.currentTenant = currentTenant;
    }

    /** {@code requests}: also every single request while somebody worked as the club. */
    @GetMapping
    public ResponseEntity<Page<PlatformAudit.Entry>> auditLog(@RequestParam(defaultValue = "false") boolean requests, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(audit.entriesOf(currentTenant.id(), requests, PageRequest.of(Math.max(0, page), Math.clamp(size, 1, MAX_PAGE_SIZE))));
    }
}

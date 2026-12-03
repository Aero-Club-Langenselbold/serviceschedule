package de.ct.manager.schedule.plugins.vf;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.validation.Valid;

/**
 * The Vereinsflieger sign in in the administration settings: API key (write only, no endpoint returns it) and security
 * question.
 */
@RestController
@RequestMapping("/settings/vf-api-key")
@PreAuthorize("hasRole('ADMIN')")
public class VFApiKeyController {

    private final VFApiKeyService service;

    public VFApiKeyController(VFApiKeyService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<VFApiKeyStatus> status() {
        return ResponseEntity.ok(service.status());
    }

    @PutMapping
    public ResponseEntity<VFApiKeyStatus> save(@Valid @RequestBody VFApiKeyRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(service.save(request, currentUser.getUsername()));
    }

    @PutMapping("/security-question")
    public ResponseEntity<VFApiKeyStatus> saveSecurityQuestion(@Valid @RequestBody VFSecurityQuestionRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(service.saveSecurityQuestion(request, currentUser.getUsername()));
    }

    @DeleteMapping
    public ResponseEntity<VFApiKeyStatus> remove(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(service.remove(currentUser.getUsername()));
    }
}

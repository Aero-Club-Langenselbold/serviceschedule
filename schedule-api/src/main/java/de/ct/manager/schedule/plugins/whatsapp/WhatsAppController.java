package de.ct.manager.schedule.plugins.whatsapp;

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
import lombok.extern.slf4j.Slf4j;

/** The WhatsApp gateway in the settings of the club; its API key is write only, no endpoint returns it. */
@RestController
@RequestMapping("/settings/whatsapp")
@PreAuthorize("hasRole('ADMIN')")
@Slf4j
public class WhatsAppController {

    private final WhatsAppSettings settings;

    public WhatsAppController(WhatsAppSettings settings) {
        this.settings = settings;
    }

    @GetMapping
    public ResponseEntity<WhatsAppStatus> status() {
        return ResponseEntity.ok(settings.status());
    }

    @PutMapping
    public ResponseEntity<WhatsAppStatus> save(@Valid @RequestBody WhatsAppRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        settings.store(request.url(), request.appUrl(), request.apiKey());
        log.info("WhatsApp gateway changed by {}", currentUser.getUsername());
        return ResponseEntity.ok(settings.status());
    }

    @DeleteMapping
    public ResponseEntity<WhatsAppStatus> remove(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        settings.remove();
        log.info("WhatsApp gateway removed by {}", currentUser.getUsername());
        return ResponseEntity.ok(settings.status());
    }
}

package de.ct.manager.schedule.tenant;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import de.ct.manager.schedule.tenant.ClubProfile.ProfileRequest;
import de.ct.manager.schedule.tenant.Tenants.PictureKind;
import de.ct.manager.schedule.tenant.Tenants.Tenant;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.ClubClock;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/**
 * The club of the session as the user interface needs it, for every member (also kiosk sessions); its administrators
 * change how it presents itself. The pictures themselves are public ({@code PublicTenantController}).
 */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/tenant/current")
public class TenantController {

    private final Tenants tenants;
    private final ClubProfile profile;
    private final ClubExport export;
    private final ClubClock clock;

    public TenantController(Tenants tenants, ClubProfile profile, ClubExport export, ClubClock clock) {
        this.tenants = tenants;
        this.profile = profile;
        this.export = export;
        this.clock = clock;
    }

    /** {@code brandingVersion} changes with every change of the branding, for the addresses of the cached pictures. */
    public record TenantResponse(String id, String slug, String name, String shortName, String primaryColor, boolean logo, boolean favicon, int brandingVersion,
            Set<ClubModule> modules) {
    }

    /** {@code 404} for a session of the platform, which has no club. */
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<TenantResponse> getCurrent() {
        Tenant tenant = profile.current();
        return ResponseEntity.ok(new TenantResponse(tenant.id(), tenant.slug(), tenant.name(), tenant.shortName(), tenant.primaryColor(), tenant.logo(), tenant.favicon(),
                tenant.brandingVersion(), tenants.modules(tenant.id())));
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<TenantResponse> save(@Valid @RequestBody ProfileRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        profile.save(request, currentUser.getUsername());
        return getCurrent();
    }

    @PutMapping(path = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<TenantResponse> saveLogo(@RequestParam("file") MultipartFile file, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        profile.savePicture(PictureKind.LOGO, file, currentUser.getUsername());
        return getCurrent();
    }

    @DeleteMapping("/logo")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<TenantResponse> removeLogo(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        profile.removePicture(PictureKind.LOGO, currentUser.getUsername());
        return getCurrent();
    }

    @PutMapping(path = "/favicon", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<TenantResponse> saveFavicon(@RequestParam("file") MultipartFile file, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        profile.savePicture(PictureKind.FAVICON, file, currentUser.getUsername());
        return getCurrent();
    }

    @DeleteMapping("/favicon")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<TenantResponse> removeFavicon(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        profile.removePicture(PictureKind.FAVICON, currentUser.getUsername());
        return getCurrent();
    }

    /** All data of the club as a ZIP, see {@link ClubExport}. */
    @GetMapping("/export")
    @PreAuthorize("hasRole('ADMIN')")
    public void export(HttpServletResponse response) throws IOException {
        Path file = export.write();
        try {
            response.setContentType("application/zip");
            response.setContentLengthLong(Files.size(file));
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                    ContentDisposition.attachment().filename(profile.current().slug() + "-" + clock.today() + ".zip").build().toString());
            Files.copy(file, response.getOutputStream());
        } finally {
            export.delete(file);
        }
    }
}

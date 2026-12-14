package de.ct.manager.schedule.authentication;

import java.time.Duration;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.tenant.InClub;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.Tenants.Picture;
import de.ct.manager.schedule.tenant.Tenants.PictureKind;
import de.ct.manager.schedule.tenant.Tenants.Tenant;

/** The active clubs for everybody, to choose one before signing in: how they present themselves and nothing about members. */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/public/tenants")
public class PublicTenantController {

    private final Tenants tenants;
    private final InClub inClub;
    private final VFApiKeyStore vfApiKeyStore;

    public PublicTenantController(Tenants tenants, InClub inClub, VFApiKeyStore vfApiKeyStore) {
        this.tenants = tenants;
        this.inClub = inClub;
        this.vfApiKeyStore = vfApiKeyStore;
    }

    /** {@code vfLogin}: its members sign in through Vereinsflieger. */
    public record PublicTenant(String id, String slug, String name, String shortName, String primaryColor, boolean logo, boolean favicon, int brandingVersion, boolean vfLogin) {
    }

    public record Branding(String name, String shortName, String primaryColor, boolean logo, boolean favicon) {
    }

    /** By name; {@code vf} limits them to the clubs with or without Vereinsflieger sign in. */
    @GetMapping
    public ResponseEntity<List<PublicTenant>> list(@RequestParam(required = false) Boolean vf) {
        return ResponseEntity.ok(tenants.active().stream()
                .map(tenant -> new PublicTenant(tenant.id(), tenant.slug(), tenant.name(), tenant.shortName(), tenant.primaryColor(), tenant.logo(),
                        tenant.favicon(), tenant.brandingVersion(), inClub.call(tenant.id(), vfApiKeyStore::isEnabled)))
                .filter(tenant -> vf == null || vf == tenant.vfLogin())
                .toList());
    }

    @GetMapping("/{slug}/branding")
    public ResponseEntity<Branding> branding(@PathVariable String slug) {
        Tenant tenant = find(slug);
        return ResponseEntity.ok(new Branding(tenant.name(), tenant.shortName(), tenant.primaryColor(), tenant.logo(), tenant.favicon()));
    }

    /** {@code 404} while the club uses the delivered logo. */
    @GetMapping("/{slug}/branding/logo")
    public ResponseEntity<byte[]> logo(@PathVariable String slug) {
        return picture(slug, PictureKind.LOGO);
    }

    @GetMapping("/{slug}/branding/favicon")
    public ResponseEntity<byte[]> favicon(@PathVariable String slug) {
        return picture(slug, PictureKind.FAVICON);
    }

    private ResponseEntity<byte[]> picture(String slug, PictureKind kind) {
        Picture picture = tenants.picture(find(slug).id(), kind).orElseThrow(PublicTenantController::notFound);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(picture.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)))
                // opened directly, a picture (SVG) must not run anything in the name of the application
                .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox")
                .body(picture.content());
    }

    private Tenant find(String slug) {
        return tenants.findActiveBySlug(slug).orElseThrow(PublicTenantController::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Club not found");
    }
}

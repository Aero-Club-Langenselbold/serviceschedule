package de.ct.manager.schedule.tenant;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.tenant.Tenants.PictureKind;
import de.ct.manager.schedule.tenant.Tenants.Tenant;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.extern.slf4j.Slf4j;

/** How the current club presents itself: names, colour, logo and favicon, maintained by its administrators. */
@Slf4j
@Service
public class ClubProfile {

    /** The palette of the check constraint of {@code tenant_branding}, so the contrasts are right. */
    public static final List<String> COLORS = List.of("red", "orange", "green", "emerald", "teal", "cyan", "sky", "blue", "indigo", "violet", "purple", "fuchsia",
            "pink", "rose");

    static final int MAX_LOGO_BYTES = 1024 * 1024;
    static final int MAX_FAVICON_BYTES = 256 * 1024;
    private static final Set<String> LOGO_TYPES = Set.of("image/png", "image/jpeg", "image/webp", "image/svg+xml");
    private static final Set<String> FAVICON_TYPES = Set.of("image/png", "image/svg+xml", "image/x-icon", "image/vnd.microsoft.icon");

    private final Tenants tenants;
    private final CurrentTenant currentTenant;

    public ClubProfile(Tenants tenants, CurrentTenant currentTenant) {
        this.tenants = tenants;
        this.currentTenant = currentTenant;
    }

    public record ProfileRequest(@NotBlank @Size(max = 100) String name, @NotBlank @Size(max = 30) String shortName, @NotBlank String primaryColor) {
    }

    /** {@code 400} for a colour outside of the palette, {@code 409} for the name of another club, which would look like this one. */
    @Transactional
    public void save(ProfileRequest request, String changedBy) {
        if (!COLORS.contains(request.primaryColor())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown colour");
        }
        String name = request.name().trim();
        Tenant club = current();
        if (tenants.isNameTaken(name, club.id())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Another club has this name");
        }
        tenants.saveProfile(club.id(), name, request.shortName().trim(), request.primaryColor());
        log.info("User {} changed the profile of the club {}", changedBy, club.slug());
    }

    /** {@code 400} for an empty file or another type, {@code 413} for one that is too large. */
    @Transactional
    public void savePicture(PictureKind kind, MultipartFile file, String changedBy) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The picture is empty");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!(kind == PictureKind.LOGO ? LOGO_TYPES : FAVICON_TYPES).contains(contentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This type of picture cannot be used");
        }
        if (file.getSize() > (kind == PictureKind.LOGO ? MAX_LOGO_BYTES : MAX_FAVICON_BYTES)) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The picture is too large");
        }
        Tenant club = current();
        try {
            tenants.savePicture(club.id(), kind, file.getBytes(), contentType);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The picture could not be read");
        }
        log.info("User {} changed the {} of the club {}", changedBy, kind, club.slug());
    }

    /** Back to the delivered picture. */
    @Transactional
    public void removePicture(PictureKind kind, String changedBy) {
        Tenant club = current();
        tenants.savePicture(club.id(), kind, null, null);
        log.info("User {} removed the {} of the club {}", changedBy, kind, club.slug());
    }

    /** {@code 404} for a session of the platform, which has no club. */
    public Tenant current() {
        return tenants.find(currentTenant.idOrNone()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No club"));
    }
}

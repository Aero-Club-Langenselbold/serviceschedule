package de.ct.manager.schedule.maintenance;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.AircraftRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.AircraftResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.AircraftSchema;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.AircraftTypeResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.ImportResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.ManualLinkRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TemplateImportRequest;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.validation.Valid;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/maintenance/aircraft")
@RequiresModule({ ClubModule.MAINTENANCE, ClubModule.DEFECTS, ClubModule.CHECKLISTS, ClubModule.WINCH })
public class MaintenanceAircraftController {

    private static final String MANAGE = "hasAnyAuthority('PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE')";

    private final MaintenanceAircraftService aircraftService;
    private final AircraftFileService fileService;
    private final AircraftSchemaService schemaService;

    public MaintenanceAircraftController(MaintenanceAircraftService aircraftService, AircraftFileService fileService, AircraftSchemaService schemaService) {
        this.aircraftService = aircraftService;
        this.fileService = fileService;
        this.schemaService = schemaService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<AircraftResponse>> getAircraft() {
        return ResponseEntity.ok(aircraftService.getAircraft());
    }

    @GetMapping("/types")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<AircraftTypeResponse>> getTypes() {
        return ResponseEntity.ok(aircraftService.getTypes());
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AircraftResponse> getAircraft(@PathVariable String id) {
        return ResponseEntity.ok(aircraftService.getAircraft(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE')")
    public ResponseEntity<AircraftResponse> create(@Valid @RequestBody AircraftRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(aircraftService.create(request, currentUser));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE')")
    public ResponseEntity<AircraftResponse> update(@PathVariable String id, @Valid @RequestBody AircraftRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(aircraftService.update(id, request, currentUser));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE')")
    public ResponseEntity<Void> delete(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        aircraftService.delete(id, currentUser);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/import-templates")
    @RequiresModule(ClubModule.MAINTENANCE)
    @PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")
    public ResponseEntity<ImportResponse> importTemplates(@PathVariable String id, @Valid @RequestBody TemplateImportRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(aircraftService.importTemplates(id, request, currentUser));
    }

    // --- schema (defects are marked on it, so it belongs to the defect book)

    @PutMapping("/{id}/schema")
    @RequiresModule(ClubModule.DEFECTS)
    @PreAuthorize(MANAGE)
    public ResponseEntity<AircraftResponse> saveSchema(@PathVariable String id, @Valid @RequestBody AircraftSchema request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        schemaService.save(id, request, currentUser);
        return ResponseEntity.ok(aircraftService.getAircraft(id));
    }

    @DeleteMapping("/{id}/schema")
    @RequiresModule(ClubModule.DEFECTS)
    @PreAuthorize(MANAGE)
    public ResponseEntity<AircraftResponse> deleteSchema(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        schemaService.delete(id, currentUser);
        return ResponseEntity.ok(aircraftService.getAircraft(id));
    }

    // --- photo and manual

    @PutMapping(path = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(MANAGE)
    public ResponseEntity<AircraftResponse> uploadPhoto(@PathVariable String id, @RequestPart("file") MultipartFile file, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        fileService.uploadPhoto(id, file, currentUser);
        return ResponseEntity.ok(aircraftService.getAircraft(id));
    }

    @DeleteMapping("/{id}/photo")
    @PreAuthorize(MANAGE)
    public ResponseEntity<AircraftResponse> deletePhoto(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        fileService.deletePhoto(id, currentUser);
        return ResponseEntity.ok(aircraftService.getAircraft(id));
    }

    /** The photo; a new upload gets a new {@code photoId}, which the UI adds as {@code ?v=}, so the browser may cache it. */
    @GetMapping("/{id}/photo")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> photo(@PathVariable String id) {
        AircraftFileService.Download photo = fileService.photo(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(photo.contentType())).cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(photo.name(), StandardCharsets.UTF_8).build().toString()).body(photo.data());
    }

    @PutMapping(path = "/{id}/manual", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(MANAGE)
    public ResponseEntity<AircraftResponse> uploadManual(@PathVariable String id, @RequestPart("file") MultipartFile file, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        fileService.uploadManual(id, file, currentUser);
        return ResponseEntity.ok(aircraftService.getAircraft(id));
    }

    @PutMapping("/{id}/manual/link")
    @PreAuthorize(MANAGE)
    public ResponseEntity<AircraftResponse> linkManual(@PathVariable String id, @Valid @RequestBody ManualLinkRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        fileService.linkManual(id, request.url(), currentUser);
        return ResponseEntity.ok(aircraftService.getAircraft(id));
    }

    @DeleteMapping("/{id}/manual")
    @PreAuthorize(MANAGE)
    public ResponseEntity<AircraftResponse> deleteManual(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        fileService.deleteManual(id, currentUser);
        return ResponseEntity.ok(aircraftService.getAircraft(id));
    }

    /** The uploaded manual, always as download ({@code nosniff}); {@code 404} without one (also for a link). */
    @GetMapping("/{id}/manual")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> manual(@PathVariable String id) {
        AircraftFileService.Download manual = fileService.manual(id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(manual.name(), StandardCharsets.UTF_8).build().toString()).body(manual.data());
    }
}

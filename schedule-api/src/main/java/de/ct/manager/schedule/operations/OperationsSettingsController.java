package de.ct.manager.schedule.operations;

import java.nio.charset.StandardCharsets;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import de.ct.manager.schedule.operations.OperationsDocuments.Download;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.ContactsRequest;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.DirectionsRequest;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.DocumentOrder;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.DocumentTitle;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.OperationsAccess;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.OperationsSettings;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RopeAssignmentRequest;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RopePositionsRequest;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.SectorsRequest;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RoleSettings;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RolesRequest;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.validation.Valid;

/**
 * The operations settings ("Betriebseinstellungen", operations administrators) and what a user may do in the
 * operations. Under /operations, so kiosk sessions reach {@code /operations/access}; the settings need a right, which
 * kiosk sessions never have.
 */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/operations")
@RequiresModule({ ClubModule.CHECKLISTS, ClubModule.WINCH })
@PreAuthorize("isAuthenticated()")
public class OperationsSettingsController {

    private final OperationsSettingsService settingsService;

    public OperationsSettingsController(OperationsSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    /** What the signed in user may do: run the flight operations, approve checklists, keep the settings. */
    @GetMapping("/access")
    public ResponseEntity<OperationsAccess> access(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.access(currentUser));
    }

    @GetMapping("/settings/roles")
    public ResponseEntity<RoleSettings> getRoles(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.getRoles(currentUser));
    }

    @PutMapping("/settings/roles")
    public ResponseEntity<RoleSettings> saveRoles(@Valid @RequestBody RolesRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.saveRoles(request, currentUser));
    }

    // --- the settings of the flight operations

    @GetMapping("/settings")
    public ResponseEntity<OperationsSettings> getSettings(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.getSettings(currentUser));
    }

    @PutMapping("/settings/directions")
    public ResponseEntity<OperationsSettings> saveDirections(@Valid @RequestBody DirectionsRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.saveDirections(request, currentUser));
    }

    @PutMapping("/settings/sectors")
    public ResponseEntity<OperationsSettings> saveSectors(@Valid @RequestBody SectorsRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.saveSectors(request, currentUser));
    }

    @PutMapping("/settings/contacts")
    public ResponseEntity<OperationsSettings> saveContacts(@Valid @RequestBody ContactsRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.saveContacts(request, currentUser));
    }

    @PutMapping("/settings/rope-positions")
    public ResponseEntity<OperationsSettings> saveRopePositions(@Valid @RequestBody RopePositionsRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.saveRopePositions(request, currentUser));
    }

    @PutMapping("/settings/rope-assignment")
    public ResponseEntity<OperationsSettings> saveRopeAssignment(@Valid @RequestBody RopeAssignmentRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.saveRopeAssignment(request, currentUser));
    }

    @PostMapping(path = "/settings/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<OperationsSettings> uploadDocument(@RequestParam("title") String title, @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(settingsService.uploadDocument(title, file, currentUser));
    }

    @PutMapping("/settings/documents/order")
    public ResponseEntity<OperationsSettings> orderDocuments(@Valid @RequestBody DocumentOrder request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.orderDocuments(request.ids(), currentUser));
    }

    @PutMapping("/settings/documents/{id}")
    public ResponseEntity<OperationsSettings> renameDocument(@PathVariable String id, @Valid @RequestBody DocumentTitle request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.renameDocument(id, request.title(), currentUser));
    }

    @DeleteMapping("/settings/documents/{id}")
    public ResponseEntity<OperationsSettings> deleteDocument(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(settingsService.deleteDocument(id, currentUser));
    }

    /** A document for flight directors and operations administrators, always as a download. */
    @GetMapping("/documents/{id}")
    public ResponseEntity<byte[]> download(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        Download file = settingsService.download(id, currentUser);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.contentType())).cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.name(), StandardCharsets.UTF_8).build().toString()).body(file.data());
    }
}

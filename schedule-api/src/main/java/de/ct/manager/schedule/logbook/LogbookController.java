package de.ct.manager.schedule.logbook;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.SortDefault;
import org.springframework.format.annotation.DateTimeFormat;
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

import de.ct.manager.schedule.logbook.LogbookDtos.LogbookEntryRequest;
import de.ct.manager.schedule.logbook.LogbookDtos.LogbookEntryResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.PhotoUpload;
import jakarta.validation.Valid;

/**
 * The logbook of the aircraft and other equipment. It lives under /maintenance so kiosk sessions reach it; who may change
 * an entry is decided in {@link LogbookService}.
 */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/maintenance/logbook")
@RequiresModule({ ClubModule.MAINTENANCE, ClubModule.DEFECTS, ClubModule.CHECKLISTS, ClubModule.WINCH })
@PreAuthorize("isAuthenticated()")
public class LogbookController {

    private final LogbookService logbookService;

    public LogbookController(LogbookService logbookService) {
        this.logbookService = logbookService;
    }

    /** The logbook, latest day first, optionally of one aircraft, one kind, a period or the entries of a defect. */
    @GetMapping
    public ResponseEntity<Page<LogbookEntryResponse>> search(@RequestParam(required = false) String aircraftId,
            @RequestParam(required = false) LogbookKind kind,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String defectId,
            @PageableDefault(size = 20) @SortDefault.SortDefaults({
                @SortDefault(sort = "date", direction = Sort.Direction.DESC),
                @SortDefault(sort = "createdAt", direction = Sort.Direction.DESC) }) Pageable pageable,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(logbookService.search(aircraftId, kind, from, to, defectId, pageable, currentUser));
    }

    /** The people who can be named as having done the work. */
    @GetMapping("/people")
    public ResponseEntity<List<Person>> getPeople() {
        return ResponseEntity.ok(logbookService.getPeople());
    }

    @GetMapping("/{id}")
    public ResponseEntity<LogbookEntryResponse> getEntry(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(logbookService.getEntry(id, currentUser));
    }

    @PostMapping
    public ResponseEntity<LogbookEntryResponse> create(@Valid @RequestBody LogbookEntryRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(logbookService.create(request, currentUser));
    }

    @PutMapping("/{id}")
    public ResponseEntity<LogbookEntryResponse> update(@PathVariable String id, @Valid @RequestBody LogbookEntryRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(logbookService.update(id, request, currentUser));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        logbookService.delete(id, currentUser);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LogbookEntryResponse> addPhoto(@PathVariable String id, @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(logbookService.addPhoto(id, file, currentUser));
    }

    @GetMapping("/photos/{id}")
    public ResponseEntity<byte[]> getPhoto(@PathVariable String id) {
        LogbookService.PhotoData photo = logbookService.getPhoto(id);
        return PhotoUpload.response(id, photo.contentType(), photo.filename(), photo.data());
    }

    @DeleteMapping("/photos/{id}")
    public ResponseEntity<LogbookEntryResponse> deletePhoto(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(logbookService.deletePhoto(id, currentUser));
    }
}

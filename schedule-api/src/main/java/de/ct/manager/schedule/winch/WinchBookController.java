package de.ct.manager.schedule.winch;

import java.time.LocalDate;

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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.PhotoUpload;
import de.ct.manager.schedule.winch.WinchDtos.WinchDirectionRequest;
import de.ct.manager.schedule.winch.WinchDtos.AccessResponse;
import de.ct.manager.schedule.winch.WinchDtos.DefectAircraftRequest;
import de.ct.manager.schedule.winch.WinchDtos.LogbookTextsRequest;
import de.ct.manager.schedule.winch.WinchDtos.WinchDriverServiceRequest;
import de.ct.manager.schedule.winch.WinchDtos.DayDetail;
import de.ct.manager.schedule.winch.WinchDtos.IncidentRequest;
import de.ct.manager.schedule.winch.WinchDtos.LaunchCountRequest;
import de.ct.manager.schedule.winch.WinchDtos.LaunchTotalRequest;
import de.ct.manager.schedule.winch.WinchDtos.RetireRopeRequest;
import de.ct.manager.schedule.winch.WinchDtos.OptionCreateRequest;
import de.ct.manager.schedule.winch.WinchDtos.OptionUpdateRequest;
import de.ct.manager.schedule.winch.WinchDtos.OrderRequest;
import de.ct.manager.schedule.winch.WinchDtos.QuestionsRequest;
import de.ct.manager.schedule.winch.WinchDtos.TypeMaterialsRequest;
import de.ct.manager.schedule.winch.WinchDtos.RemarkRequest;
import de.ct.manager.schedule.winch.WinchDtos.SettingsResponse;
import de.ct.manager.schedule.winch.WinchTrainingDtos.TrainingLaunchesRequest;
import de.ct.manager.schedule.winch.WinchTrainingDtos.TrainingRequest;
import jakarta.validation.Valid;

/**
 * The winch book. It lives under /maintenance so kiosk sessions reach it. Only winch drivers and winch book
 * administrators use it at all ({@link WinchBookAccess}, 403 for everybody else); who may do what inside is decided
 * in {@link WinchBookService}.
 */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/maintenance/winch")
@RequiresModule(ClubModule.WINCH)
@PreAuthorize("@winchBookAccess.canUse(authentication)")
public class WinchBookController {

    private final WinchBookService winchBookService;
    private final WinchBookAccess winchBookAccess;

    public WinchBookController(WinchBookService winchBookService, WinchBookAccess winchBookAccess) {
        this.winchBookService = winchBookService;
        this.winchBookAccess = winchBookAccess;
    }

    /** Whether the caller may use the winch book (every signed in user may ask; the UI hides the winch book otherwise). */
    @GetMapping("/access")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AccessResponse> getAccess(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(new AccessResponse(winchBookAccess.canUse(currentUser)));
    }

    // --- settings: ropes and incident types

    @GetMapping("/settings")
    public ResponseEntity<SettingsResponse> getSettings() {
        return ResponseEntity.ok(winchBookService.getSettings());
    }

    /** Links the winch book to the equipment of the defect book that is the winch (winch book administrators). */
    @PutMapping("/settings/defect-aircraft")
    public ResponseEntity<SettingsResponse> setDefectAircraft(@RequestBody DefectAircraftRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.setDefectAircraft(request.aircraftId(), currentUser));
    }

    /** Chooses the service of the winch drivers, which winch instructors need (winch book administrators). */
    @PutMapping("/settings/winch-driver-service")
    public ResponseEntity<SettingsResponse> setWinchDriverService(@RequestBody WinchDriverServiceRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.setWinchDriverService(request.serviceId(), currentUser));
    }

    /** Replaces the templates of the texts written into the logbook (winch book administrators). */
    @PutMapping("/settings/logbook-texts")
    public ResponseEntity<SettingsResponse> setLogbookTexts(@Valid @RequestBody LogbookTextsRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.setLogbookTexts(request.texts(), currentUser));
    }

    @PostMapping("/settings/{kind}")
    public ResponseEntity<SettingsResponse> createOption(@PathVariable String kind, @Valid @RequestBody OptionCreateRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(winchBookService.createOption(kind(kind), request.name(), currentUser));
    }

    @PutMapping("/settings/{kind}/order")
    public ResponseEntity<SettingsResponse> reorder(@PathVariable String kind, @Valid @RequestBody OrderRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.reorder(kind(kind), request.ids(), currentUser));
    }

    /** Retires a rope and puts a new one with the same name, no launches and no incidents in its place (winch book administrators). */
    @PostMapping("/settings/ropes/{id}/retire")
    public ResponseEntity<SettingsResponse> retireRope(@PathVariable String id, @Valid @RequestBody(required = false) RetireRopeRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.retireRope(id, request == null ? null : request.comment(), currentUser));
    }

    /** Sets the total of a rope, e.g. 0 to reset it (winch book administrators). */
    @PutMapping("/settings/ropes/{id}/launch-total")
    public ResponseEntity<SettingsResponse> setLaunchTotal(@PathVariable String id, @Valid @RequestBody LaunchTotalRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.setLaunchTotal(id, request.launchTotal(), currentUser));
    }

    /** Replaces the questions the winch driver answers for an incident type (winch book administrators). */
    @PutMapping("/settings/incident-types/{id}/questions")
    public ResponseEntity<SettingsResponse> setQuestions(@PathVariable String id, @Valid @RequestBody QuestionsRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.setQuestions(id, request.questions(), currentUser));
    }

    /** Sets the items of the inventory that may be used to fix an incident of the type, none = every item (winch book administrators). */
    @PutMapping("/settings/incident-types/{id}/materials")
    @RequiresModule(ClubModule.INVENTORY)
    public ResponseEntity<SettingsResponse> setTypeMaterials(@PathVariable String id, @Valid @RequestBody TypeMaterialsRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.setTypeMaterials(id, request.itemIds(), currentUser));
    }

    @PutMapping("/settings/{kind}/{id}")
    public ResponseEntity<SettingsResponse> updateOption(@PathVariable String kind, @PathVariable String id, @Valid @RequestBody OptionUpdateRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.updateOption(kind(kind), id, request.name(), request.active(), currentUser));
    }

    /** Deletes the option, or deactivates it if entries refer to it. */
    @DeleteMapping("/settings/{kind}/{id}")
    public ResponseEntity<SettingsResponse> removeOption(@PathVariable String kind, @PathVariable String id,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.removeOption(kind(kind), id, currentUser));
    }

    private static WinchOptionKind kind(String kind) {
        return switch (kind) {
            case "ropes" -> WinchOptionKind.ROPES;
            case "incident-types" -> WinchOptionKind.INCIDENT_TYPES;
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown list " + kind);
        };
    }

    // --- days (earlier days are found through their entries in the logbook of the winch)

    @GetMapping("/days/today")
    public ResponseEntity<DayDetail> getToday(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.getDay(winchBookService.today(), currentUser));
    }

    @GetMapping("/days/{date}")
    public ResponseEntity<DayDetail> getDay(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.getDay(date, currentUser));
    }

    @PutMapping("/days/{date}/remark")
    public ResponseEntity<DayDetail> saveDayRemark(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Valid @RequestBody RemarkRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.saveDayRemark(date, request, currentUser));
    }

    @PutMapping("/days/{date}/ropes/{ropeId}/remark")
    public ResponseEntity<DayDetail> saveRopeRemark(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @PathVariable String ropeId, @Valid @RequestBody RemarkRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.saveRopeRemark(date, ropeId, request, currentUser));
    }

    /** The operating direction the winch driver sets for today, null takes it back (see WinchBookService#setDirection). */
    @PutMapping("/direction")
    public ResponseEntity<DayDetail> setDirection(@Valid @RequestBody WinchDirectionRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.setDirection(request.directionId(), currentUser));
    }

    /** Sets the launches of a rope on a day (today everybody, earlier days winch book administrators). */
    @PutMapping("/days/{date}/ropes/{ropeId}/launches")
    public ResponseEntity<DayDetail> setLaunches(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @PathVariable String ropeId, @Valid @RequestBody LaunchCountRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.setLaunches(date, ropeId, request.launches(), currentUser));
    }

    // --- incidents, photos and launches, always recorded for today

    /** Counts one more launch of a rope today. */
    @PostMapping("/ropes/{ropeId}/launches")
    public ResponseEntity<DayDetail> countLaunch(@PathVariable String ropeId, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.countLaunch(ropeId, currentUser));
    }

    /** A winch student at the side of an instructor, with the launches the student made (see WinchBookService#addTraining). */
    @PostMapping("/days/{date}/trainings")
    public ResponseEntity<DayDetail> addTraining(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Valid @RequestBody TrainingRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.addTraining(date, request, currentUser));
    }

    @PutMapping("/trainings/{id}")
    public ResponseEntity<DayDetail> setTrainingLaunches(@PathVariable String id, @Valid @RequestBody TrainingLaunchesRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.setTrainingLaunches(id, request.launches(), currentUser));
    }

    @DeleteMapping("/trainings/{id}")
    public ResponseEntity<DayDetail> deleteTraining(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.deleteTraining(id, currentUser));
    }

    @PostMapping("/incidents")
    public ResponseEntity<DayDetail> addIncident(@Valid @RequestBody IncidentRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(winchBookService.addIncident(request, currentUser));
    }

    @DeleteMapping("/incidents/{id}")
    public ResponseEntity<DayDetail> deleteIncident(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.deleteIncident(id, currentUser));
    }

    @PostMapping(path = "/ropes/{ropeId}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DayDetail> addPhoto(@PathVariable String ropeId, @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(winchBookService.addPhoto(ropeId, file, currentUser));
    }

    @GetMapping("/photos/{id}")
    public ResponseEntity<byte[]> getPhoto(@PathVariable String id) {
        WinchBookService.PhotoData photo = winchBookService.getPhoto(id);
        return PhotoUpload.response(id, photo.contentType(), photo.filename(), photo.data());
    }

    @DeleteMapping("/photos/{id}")
    public ResponseEntity<DayDetail> deletePhoto(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(winchBookService.deletePhoto(id, currentUser));
    }
}

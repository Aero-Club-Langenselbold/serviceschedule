package de.ct.manager.schedule.flightops;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import de.ct.manager.schedule.flightops.FlightOpsDtos.CorrectionRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.DayView;
import de.ct.manager.schedule.flightops.FlightOpsDtos.DirectionRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.GrantRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.InstructorsRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.MomentRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.StartRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.WithdrawRequest;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * The flight operations ("Flugbetrieb", {@link FlightOpsService}): every member reads the days and their minutes,
 * flight directors and operations administrators run them. Under {@code /operations} so kiosk sessions reach it.
 */
@RestController
@RequestMapping("/operations/flight")
@RequiresModule({ ClubModule.CHECKLISTS, ClubModule.WINCH })
@PreAuthorize("isAuthenticated()")
public class FlightOpsController {

    private final FlightOpsService service;
    private final FlightOpsProtocol protocol;
    private final FlightOpsChannels channels;

    public FlightOpsController(FlightOpsService service, FlightOpsProtocol protocol, FlightOpsChannels channels) {
        this.service = service;
        this.protocol = protocol;
        this.channels = channels;
    }

    @GetMapping("/today")
    public DayView today(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return service.today(currentUser);
    }

    @GetMapping("/days/{date}")
    public DayView day(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return service.day(date, currentUser);
    }

    @GetMapping("/days/{date}/protocol")
    public ResponseEntity<byte[]> protocol(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date, @RequestParam(defaultValue = "de") String lang) {
        FlightOpsProtocol.File file = protocol.create(date, lang);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.name()).build().toString()).body(file.content());
    }

    @PostMapping("/today/start")
    public DayView start(@Valid @RequestBody StartRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return service.start(request, currentUser);
    }

    @PostMapping("/today/take-over")
    public DayView takeOver(@Valid @RequestBody MomentRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return service.takeOver(request, currentUser);
    }

    @PostMapping("/today/instructors")
    public DayView instructors(@Valid @RequestBody InstructorsRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return service.setInstructors(request, currentUser);
    }

    @PostMapping("/today/direction")
    public DayView direction(@Valid @RequestBody DirectionRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return service.setDirection(request, currentUser);
    }

    @PostMapping("/today/releases")
    public DayView grant(@Valid @RequestBody GrantRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return service.grant(request, currentUser);
    }

    @PostMapping("/today/releases/{grantId}/withdraw")
    public DayView withdraw(@PathVariable String grantId, @Valid @RequestBody WithdrawRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return service.withdraw(grantId, request, currentUser);
    }

    @PostMapping("/today/end")
    public DayView end(@Valid @RequestBody MomentRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return service.end(request, currentUser);
    }

    @PostMapping("/days/{date}/events/{eventId}/correct")
    public DayView correct(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date, @PathVariable String eventId,
            @Valid @RequestBody CorrectionRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return service.correct(date, eventId, request, currentUser);
    }

    /** Live: {@value FlightOpsChannels#CHANGED} whenever something was entered. */
    @GetMapping("/stream")
    public ResponseEntity<SseEmitter> stream(HttpServletRequest http) {
        return channels.open(http);
    }
}

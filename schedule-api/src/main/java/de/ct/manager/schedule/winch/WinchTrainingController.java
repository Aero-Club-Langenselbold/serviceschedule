package de.ct.manager.schedule.winch;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.winch.WinchTrainingDtos.RolesRequest;
import de.ct.manager.schedule.winch.WinchTrainingDtos.TotalsRequest;
import de.ct.manager.schedule.winch.WinchTrainingDtos.TrainingOverview;

/**
 * Winch training overview and roles: operations and member administrators. Not under /maintenance, so kiosk sessions
 * do not reach it; the students themselves are entered in the winch book.
 */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/winch-training")
@RequiresModule(ClubModule.WINCH)
@PreAuthorize("hasAnyAuthority('PERMISSION_OPERATIONS_MANAGE', 'PERMISSION_MEMBER_MANAGE')")
public class WinchTrainingController {

    private final WinchTrainingService service;

    public WinchTrainingController(WinchTrainingService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<TrainingOverview> overview(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(service.overview(currentUser));
    }

    @PutMapping("/members/{participantId}/roles")
    public ResponseEntity<TrainingOverview> setRoles(@PathVariable String participantId, @RequestBody RolesRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(service.setRoles(participantId, request, currentUser));
    }

    /** Sets the totals of a student (launches, days), e.g. taken over from an earlier system or 0 to start anew. */
    @PutMapping("/students/{participantId}/totals")
    public ResponseEntity<TrainingOverview> setTotals(@PathVariable String participantId, @Valid @RequestBody TotalsRequest request,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(service.setTotals(participantId, request, currentUser));
    }
}

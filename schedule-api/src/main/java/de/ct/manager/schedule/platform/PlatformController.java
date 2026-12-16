package de.ct.manager.schedule.platform;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import de.ct.manager.schedule.authentication.JwtResponse;
import de.ct.manager.schedule.live.LiveChannels;
import de.ct.manager.schedule.platform.PlatformClubService.AdminInvited;
import de.ct.manager.schedule.platform.PlatformClubService.AdminRequest;
import de.ct.manager.schedule.platform.PlatformClubService.ClubNames;
import de.ct.manager.schedule.platform.PlatformClubService.LostRight;
import de.ct.manager.schedule.platform.PlatformClubService.DeletionRequest;
import de.ct.manager.schedule.platform.PlatformClubService.ModulesRequest;
import de.ct.manager.schedule.platform.PlatformClubService.NewClub;
import de.ct.manager.schedule.platform.PlatformClubService.PlatformClubs;
import de.ct.manager.schedule.platform.PlatformClubService.StatusRequest;
import de.ct.manager.schedule.security.AuthTokenFilter;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** The clubs of the installation and the log of the platform, for super administrators. Shows no data of the clubs. */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/platform")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlatformController {

    private static final int MAX_PAGE_SIZE = 100;

    private final PlatformClubService clubs;
    private final PlatformAudit audit;
    private final ClubWorkService clubWork;
    private final JwtUtils jwtUtils;
    private final LiveChannels liveChannels;

    public PlatformController(PlatformClubService clubs, PlatformAudit audit, ClubWorkService clubWork, JwtUtils jwtUtils, LiveChannels liveChannels) {
        this.clubWork = clubWork;
        this.clubs = clubs;
        this.audit = audit;
        this.jwtUtils = jwtUtils;
        this.liveChannels = liveChannels;
    }

    @GetMapping("/tenants")
    public ResponseEntity<PlatformClubs> list(HttpServletRequest http) {
        return ResponseEntity.ok(clubs.list(loginMethod(http)));
    }

    @PostMapping("/tenants")
    public ResponseEntity<PlatformClubs> create(@Valid @RequestBody NewClub request, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        return ResponseEntity.ok(clubs.create(request, currentUser.getUsername(), loginMethod(http)));
    }

    @PutMapping("/tenants/{id}")
    public ResponseEntity<PlatformClubs> rename(@PathVariable String id, @Valid @RequestBody ClubNames request, @AuthenticationPrincipal UserDetailsImpl currentUser,
            HttpServletRequest http) {
        return ResponseEntity.ok(clubs.rename(id, request, currentUser.getUsername(), loginMethod(http)));
    }

    @PutMapping("/tenants/{id}/status")
    public ResponseEntity<PlatformClubs> setStatus(@PathVariable String id, @Valid @RequestBody StatusRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser,
            HttpServletRequest http) {
        return ResponseEntity.ok(clubs.setActive(id, request.active(), currentUser.getUsername(), loginMethod(http)));
    }

    @PostMapping("/tenants/{id}/deletion")
    public ResponseEntity<PlatformClubs> planDeletion(@PathVariable String id, @Valid @RequestBody DeletionRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser,
            HttpServletRequest http) {
        return ResponseEntity.ok(clubs.planDeletion(id, request, currentUser.getUsername(), loginMethod(http)));
    }

    @DeleteMapping("/tenants/{id}/deletion")
    public ResponseEntity<PlatformClubs> cancelDeletion(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        return ResponseEntity.ok(clubs.cancelDeletion(id, currentUser.getUsername(), loginMethod(http)));
    }

    @PostMapping("/tenants/{id}/administrator")
    public ResponseEntity<AdminInvited> inviteAdministrator(@PathVariable String id, @Valid @RequestBody AdminRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser,
            HttpServletRequest http) {
        return ResponseEntity.ok(clubs.inviteAdministrator(id, request, currentUser, loginMethod(http)));
    }

    /** What switching the modules would take away from the members. */
    @PostMapping("/tenants/{id}/modules/preview")
    public ResponseEntity<List<LostRight>> previewModules(@PathVariable String id, @Valid @RequestBody ModulesRequest request) {
        return ResponseEntity.ok(clubs.previewModules(id, request));
    }

    @PutMapping("/tenants/{id}/modules")
    public ResponseEntity<PlatformClubs> setModules(@PathVariable String id, @Valid @RequestBody ModulesRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser,
            HttpServletRequest http) {
        return ResponseEntity.ok(clubs.setModules(id, request, currentUser.getUsername(), loginMethod(http)));
    }

    /** A short session as administrator of the club, every request of it is noted. */
    @PostMapping("/tenants/{id}/impersonate")
    public ResponseEntity<JwtResponse> workAsClub(@PathVariable String id, HttpServletRequest http) {
        return ResponseEntity.ok(clubWork.enter(id, AuthTokenFilter.parseJwt(http)));
    }

    /** Open to every session, the one working as a club has no platform role; {@code 400} for others. */
    @PostMapping("/impersonation/stop")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<JwtResponse> stopWorkingAsClub(HttpServletRequest http) {
        return ResponseEntity.ok(clubWork.leave(AuthTokenFilter.parseJwt(http)));
    }

    @GetMapping("/audit-log")
    public ResponseEntity<Page<PlatformAudit.Entry>> auditLog(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(audit.entries(PageRequest.of(Math.max(0, page), Math.clamp(size, 1, MAX_PAGE_SIZE))));
    }

    /**
     * A live channel without content, to check with {@code curl -N} whether the proxies of an installation pass the signals
     * on at once and keep quiet connections open (README, Live channel).
     */
    @GetMapping("/live-test")
    public ResponseEntity<SseEmitter> testLiveChannel(HttpServletRequest http) {
        return liveChannels.open("live-test", http);
    }

    private LoginMethod loginMethod(HttpServletRequest http) {
        return jwtUtils.getLoginMethod(AuthTokenFilter.parseJwt(http));
    }
}

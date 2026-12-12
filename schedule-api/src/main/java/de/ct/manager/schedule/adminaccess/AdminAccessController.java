package de.ct.manager.schedule.adminaccess;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.adminaccess.AdminAccessDtos.AccessRequest;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.AccessStatus;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.Enrolment;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.InvitationResponse;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.SetupCheckRequest;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.SetupInfo;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.SetupRequest;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.SignInRequest;
import de.ct.manager.schedule.authentication.JwtResponse;
import de.ct.manager.schedule.security.AuthTokenFilter;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * Admin sign in and its one-time links ({@code /auth/admin}, public), the own access ({@code /user/me/admin-access}) and
 * links for others ({@code /user/{id}/admin-invitation}). Tokens of links are sent in the body, never in the URL.
 */
@RestController
public class AdminAccessController {

    private final AdminAccessService service;
    private final JwtUtils jwtUtils;

    public AdminAccessController(AdminAccessService service, JwtUtils jwtUtils) {
        this.service = service;
        this.jwtUtils = jwtUtils;
    }

    @PostMapping("/auth/admin/signin")
    public ResponseEntity<JwtResponse> signIn(@Valid @RequestBody SignInRequest request, HttpServletRequest http) {
        return ResponseEntity.ok(service.signIn(request, http.getRemoteAddr()));
    }

    @PostMapping("/auth/admin/setup/check")
    public ResponseEntity<SetupInfo> checkSetup(@Valid @RequestBody SetupCheckRequest request) {
        return ResponseEntity.ok(service.checkSetup(request.token()));
    }

    @PostMapping("/auth/admin/setup")
    public ResponseEntity<JwtResponse> completeSetup(@Valid @RequestBody SetupRequest request) {
        return ResponseEntity.ok(service.completeSetup(request));
    }

    @GetMapping("/user/me/admin-access")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AccessStatus> status(@AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        return ResponseEntity.ok(service.status(currentUser.getUsername(), ownSession(http)));
    }

    @PostMapping("/user/me/admin-access/enrolment")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Enrolment> startEnrolment(@AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        ownSession(http);
        return ResponseEntity.ok(service.startOwnEnrolment(currentUser.getUsername()));
    }

    @PutMapping("/user/me/admin-access")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AccessStatus> save(@Valid @RequestBody AccessRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        return ResponseEntity.ok(service.saveOwnAccess(currentUser.getUsername(), ownSession(http), request));
    }

    @PostMapping("/user/{id}/admin-invitation")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<InvitationResponse> invite(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        ownSession(http);
        return ResponseEntity.ok(service.invite(id, currentUser));
    }

    /** How the session was opened; somebody working as another user never touches admin accesses in their name. */
    private LoginMethod ownSession(HttpServletRequest http) {
        String token = AuthTokenFilter.parseJwt(http);
        if (token == null) {
            return null;
        }
        if (jwtUtils.getImpersonatorFromJwtToken(token) != null) {
            throw new AccessDeniedException("Not while working as another user");
        }
        return jwtUtils.getLoginMethod(token);
    }
}

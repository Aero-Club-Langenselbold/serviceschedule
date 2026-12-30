package de.ct.manager.schedule.user;

import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.SortDefault;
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

import de.ct.manager.schedule.authentication.JwtResponse;
import de.ct.manager.schedule.plugins.whatsapp.WhatsAppSettings;
import de.ct.manager.schedule.security.AuthTokenFilter;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.security.OwnSession;
import de.ct.manager.schedule.user.UserSettings.KioskPinRequest;
import de.ct.manager.schedule.user.UserSettings.WhatsAppRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/user")
public class UserController {

    private final UserService userService;

    private final JwtUtils jwtUtils;

    private final OwnSession ownSession;

    private final WhatsAppSettings whatsApp;

    public UserController(UserService userService, JwtUtils jwtUtils, OwnSession ownSession, WhatsAppSettings whatsApp) {
        this.userService = userService;
        this.jwtUtils = jwtUtils;
        this.ownSession = ownSession;
        this.whatsApp = whatsApp;
    }

    @GetMapping("/page")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<UserOverview>> getUsers(@SortDefault(sort = "username") @PageableDefault(size = 20) final Pageable pageable, @RequestParam(required = false) String search) {
        return ResponseEntity.ok(userService.getUsers(pageable, search));
    }

    @GetMapping("/admins")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserOverview>> getAdmins() {
        return ResponseEntity.ok(userService.getAdmins());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserOverview> addUser(@Valid @RequestBody AddUserRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(userService.addUser(request, currentUser.getUsername()));
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserPermission>> getPermissions() {
        return ResponseEntity.ok(userService.getGrantablePermissions());
    }

    @PutMapping("/{id}/permissions")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserOverview> updatePermissions(@PathVariable String id, @RequestBody Set<UserPermission> permissions, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(userService.updatePermissions(id, permissions, currentUser.getUsername()));
    }

    @GetMapping("/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserRole>> getRoles() {
        return ResponseEntity.ok(UserRole.assignable());
    }

    @PutMapping("/{id}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserOverview> updateRoles(@PathVariable String id, @RequestBody Set<UserRole> roles, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(userService.updateRoles(id, roles, currentUser.getUsername()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteUser(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        userService.deleteUser(id, currentUser.getUsername());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/impersonate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<JwtResponse> impersonate(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest request) {
        return ResponseEntity.ok(userService.impersonate(id, currentUser.getUsername(), AuthTokenFilter.parseJwt(request)));
    }

    /** The personal settings of the signed in user. */
    @GetMapping("/me/settings")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<UserSettings> getSettings(@AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        return ResponseEntity.ok(complete(userService.getSettings(currentUser.getUsername()), currentUser, http));
    }

    @PutMapping("/me/kiosk-pin")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<UserSettings> setKioskPin(@Valid @RequestBody KioskPinRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        return ResponseEntity.ok(complete(userService.setKioskPin(currentUser.getUsername(), request.pin()), currentUser, http));
    }

    @DeleteMapping("/me/kiosk-pin")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<UserSettings> deleteKioskPin(@AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        return ResponseEntity.ok(complete(userService.deleteKioskPin(currentUser.getUsername()), currentUser, http));
    }

    /** The member, or an administrator working as them. */
    @PutMapping("/me/whatsapp-notifications")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<UserSettings> setWhatsAppNotifications(@Valid @RequestBody WhatsAppRequest request, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest http) {
        ownSession.requireMember(http);
        return ResponseEntity.ok(complete(userService.setWhatsAppNotifications(currentUser.getUsername(), request.enabled()), currentUser, http));
    }

    // Open to any authenticated user: during an impersonation the caller holds the rights of the impersonated user.
    @PostMapping("/impersonation/stop")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<JwtResponse> stopImpersonation(HttpServletRequest request) {
        return ResponseEntity.ok(userService.stopImpersonation(AuthTokenFilter.parseJwt(request)));
    }

    private UserSettings complete(UserSettings settings, UserDetailsImpl currentUser, HttpServletRequest http) {
        String token = AuthTokenFilter.parseJwt(http);
        boolean holdsIt = currentUser.getAuthorities().stream().anyMatch(authority -> UserRole.ROLE_SUPER_ADMIN.name().equals(authority.getAuthority()));
        // a session with the password of one club says nothing about whose account it is, and somebody working as the user is not told
        boolean withheld = !holdsIt && jwtUtils.getLoginMethod(token) == LoginMethod.VF && jwtUtils.getImpersonatorFromJwtToken(token) == null
                && jwtUtils.getClubWork(token) == null
                && userService.isSuperAdmin(currentUser.getUsername());
        return new UserSettings(settings.username(), settings.kioskPinSet(), withheld, settings.whatsAppNotifications(), whatsApp.gateway().isPresent());
    }
}

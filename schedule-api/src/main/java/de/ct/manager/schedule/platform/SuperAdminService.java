package de.ct.manager.schedule.platform;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.adminaccess.AdminAccessService;
import de.ct.manager.schedule.platform.PlatformAudit.Action;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Super administrators about each other: who is one, granting and revoking the role, with a note in the log. */
@Service
public class SuperAdminService {

    private final UserService userService;
    private final UserRepository userRepository;
    private final AdminAccessService adminAccess;
    private final PlatformAudit audit;

    public SuperAdminService(UserService userService, UserRepository userRepository, AdminAccessService adminAccess, PlatformAudit audit) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.adminAccess = adminAccess;
        this.audit = audit;
    }

    /** {@code adminAccess}: with several clubs only they get on the platform whatever the sign in of their club is. */
    public record SuperAdmin(String id, String username, String name, boolean adminAccess) {
    }

    public record GrantRequest(@NotBlank @Size(max = 50) String username) {
    }

    @Transactional(readOnly = true)
    public List<SuperAdmin> list() {
        return userService.getSuperAdmins().stream().map(admin -> new SuperAdmin(admin.id(), admin.username(), admin.name(),
                userRepository.findById(admin.id()).filter(adminAccess::hasAccess).isPresent())).toList();
    }

    /** By e-mail address, {@code 404} without account. */
    @Transactional
    public List<SuperAdmin> grantTo(String username, String caller) {
        User user = userRepository.findFirstByUsernameIgnoreCaseAndDeletedAtIsNull(username.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No account with this e-mail address"));
        return grant(user.getId(), caller);
    }

    @Transactional
    public List<SuperAdmin> grant(String userId, String caller) {
        boolean before = isSuperAdmin(userId);
        userService.grantSuperAdmin(userId, caller);
        if (!before) {
            audit.record(Action.SUPER_ADMIN_GRANTED, caller, null, usernameOf(userId));
        }
        return list();
    }

    @Transactional
    public List<SuperAdmin> revoke(String userId, String caller) {
        boolean before = isSuperAdmin(userId);
        userService.revokeSuperAdmin(userId, caller);
        if (before) {
            audit.record(Action.SUPER_ADMIN_REVOKED, caller, null, usernameOf(userId));
        }
        return list();
    }

    private boolean isSuperAdmin(String userId) {
        return userRepository.findByIdAndDeletedAtIsNull(userId).filter(User::isSuperAdmin).isPresent();
    }

    private String usernameOf(String userId) {
        return userRepository.findById(userId).map(User::getUsername).orElse(null);
    }
}

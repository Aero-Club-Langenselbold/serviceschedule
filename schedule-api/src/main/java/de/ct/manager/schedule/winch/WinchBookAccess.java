package de.ct.manager.schedule.winch;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.winch.WinchDtos.AccessResponse;

/**
 * Who reads and writes the winch book: winch drivers (members holding the service of the winch drivers chosen in the
 * settings of the winch book, see {@link WinchTrainingRoles#isWinchDriver}) and winch book administrators
 * ({@link MaintenanceAccess#canManageWinch}). Kiosk sessions hold no administrator rights, so on a tablet only winch
 * drivers get in. While no service is chosen only the administrators do. The rest of the maintenance module (logbook,
 * defect book, checklists) is open to every member as before, the entries the winch book writes into the logbook too.
 */
@Component
public class WinchBookAccess {

    private final WinchTrainingRoles roles;
    private final MaintenanceAccess access;

    public WinchBookAccess(WinchTrainingRoles roles, MaintenanceAccess access) {
        this.roles = roles;
        this.access = access;
    }

    /** For {@code @PreAuthorize}: the principal of the request may use the winch book. */
    public boolean canUse(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof UserDetailsImpl user && canUse(user);
    }

    public boolean canUse(UserDetailsImpl currentUser) {
        return currentUser != null && (access.canManageWinch(currentUser) || roles.memberOf(currentUser).map(roles::isWinchDriver).orElse(false));
    }

    /** {@link #canUse} and the roles of the winch the signed in member has. */
    public AccessResponse access(UserDetailsImpl currentUser) {
        Participant member = roles.memberOf(currentUser).orElse(null);
        return new AccessResponse(canUse(currentUser), roles.isWinchDriver(member), roles.isInstructor(member), roles.isStudent(member));
    }
}

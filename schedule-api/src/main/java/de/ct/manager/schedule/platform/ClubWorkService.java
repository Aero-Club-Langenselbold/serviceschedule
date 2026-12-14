package de.ct.manager.schedule.platform;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.authentication.JwtResponse;
import de.ct.manager.schedule.platform.PlatformAudit.Action;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.security.JwtUtils.ClubWork;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.InClub;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;

/**
 * The only way of super administrators to the data of a club they do not administer themselves: a short session as its
 * administrator, without the platform role. {@code AuthTokenFilter} notes every request of it before it is answered, the
 * administrators of the club read the log ({@link ClubAuditController}).
 */
@Service
public class ClubWorkService {

    private final Tenants tenants;
    private final InClub inClub;
    private final PlatformAudit audit;
    private final JwtUtils jwtUtils;
    private final UserRepository userRepository;
    private final MembershipService memberships;

    public ClubWorkService(Tenants tenants, InClub inClub, PlatformAudit audit, JwtUtils jwtUtils, UserRepository userRepository, MembershipService memberships) {
        this.tenants = tenants;
        this.inClub = inClub;
        this.audit = audit;
        this.jwtUtils = jwtUtils;
        this.userRepository = userRepository;
        this.memberships = memberships;
    }

    /** {@code token} is the session on the platform, its club is kept for the way back. {@code 409} for a club that is not active. */
    public JwtResponse enter(String id, String token) {
        if (tenants.find(id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Club not found");
        }
        if (!tenants.isActive(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The club is not active");
        }
        User user = find(jwtUtils.getUserNameFromJwtToken(token));
        ClubWork work = new ClubWork(user.getUsername(), TenantContext.current());
        audit.record(Action.CLUB_ENTERED, user.getUsername(), id, null);
        UserDetailsImpl details = UserDetailsImpl.clubWorker(user);
        return inClub.call(id, () -> JwtResponse.ofClubWork(jwtUtils.generateClubWorkToken(work, jwtUtils.getLoginMethod(token)), details, null));
    }

    /** Back to the platform, in the club of before as long as it still is one of theirs. */
    public JwtResponse leave(String token) {
        ClubWork work = jwtUtils.getClubWork(token);
        if (work == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not working as a club");
        }
        LoginMethod loginMethod = jwtUtils.getLoginMethod(token);
        User user = find(work.superAdmin());
        audit.record(Action.CLUB_LEFT, work.superAdmin(), TenantContext.current(), null);
        return inClub.call(tenants.isActive(work.homeTenantId()) ? work.homeTenantId() : null, () -> {
            UserDetailsImpl details = memberships.details(user, loginMethod);
            return JwtResponse.of(jwtUtils.generateJwtToken(details, loginMethod), details, null);
        });
    }

    private User find(String username) {
        return userRepository.findByUsername(username).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}

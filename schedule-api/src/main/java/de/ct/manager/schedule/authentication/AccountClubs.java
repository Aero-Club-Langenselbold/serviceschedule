package de.ct.manager.schedule.authentication;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.InClub;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.Tenants.Tenant;
import de.ct.manager.schedule.user.TenantMembership;
import de.ct.manager.schedule.user.TenantMembershipRepository;
import de.ct.manager.schedule.user.User;

/**
 * The clubs an account belongs to, beyond the current one. Asks every club in turn, as each only shows its own
 * memberships (Hibernate and row level security alike). Only for the account itself: nobody else may learn where somebody
 * is a member.
 */
@Service
public class AccountClubs {

    private final Tenants tenants;
    private final InClub inClub;
    private final TenantMembershipRepository membershipRepository;
    private final VFApiKeyStore vfApiKeyStore;

    public AccountClubs(Tenants tenants, InClub inClub, TenantMembershipRepository membershipRepository, VFApiKeyStore vfApiKeyStore) {
        this.tenants = tenants;
        this.inClub = inClub;
        this.membershipRepository = membershipRepository;
        this.vfApiKeyStore = vfApiKeyStore;
    }

    /**
     * An active club of the account: administrator there, whether its members sign in through Vereinsflieger, and the hash
     * of the password that only opens this club, if there is one. {@code byAccount}: the account opens it
     * ({@link TenantMembership#isOpenToAccount()}); otherwise nobody signed in with the account may learn about the club.
     */
    public record AccountClub(Tenant tenant, boolean admin, boolean vfLogin, boolean byAccount, String clubPassword) {

        /**
         * Whether a session gets in without signing in anew. A password opens the clubs that use passwords. Vereinsflieger
         * only vouches for the members of the club whose key was used, so it opens no other one, and the members of a club
         * with a key always come through it; the admin sign in also opens those, for its administrators. A password of one
         * club opens no other.
         */
        public boolean opensTo(LoginMethod loginMethod) {
            return switch (loginMethod) {
                case LOCAL -> byAccount && !vfLogin;
                case ADMIN -> byAccount && (!vfLogin || admin);
                case CLUB, VF, KIOSK -> false;
                case null -> false;
            };
        }
    }

    /** The active clubs by name in which the membership of the account did not end. */
    public List<AccountClub> of(User user) {
        return user == null || user.isDeleted() ? List.of()
                : tenants.active().stream().flatMap(tenant -> inClub.call(tenant.id(), () -> clubOf(tenant, user.getId())).stream()).toList();
    }

    private Optional<AccountClub> clubOf(Tenant tenant, String userId) {
        return membershipRepository.findByUser_Id(userId).filter(TenantMembership::isActive)
                .map(membership -> new AccountClub(tenant, membership.isAdmin(), vfApiKeyStore.isEnabled(), membership.isOpenToAccount(), membership.getPassword()));
    }

    /**
     * Whether the current club alone may decide about the account: no other club and not the platform depends on it.
     * Otherwise its administrators could reach those through the account.
     */
    public boolean isOnlyHere(User user) {
        return tenants.allIds().size() == 1 || (!(tenants.isShared() && user.isSuperAdmin()) && !belongsToAnotherClub(user));
    }

    /** Also a club that is disabled at the moment: its members keep their accounts. */
    public boolean belongsToAnotherClub(User user) {
        return tenants.allIds().stream().filter(id -> !id.equals(TenantContext.current()))
                .anyMatch(id -> inClub.call(id, () -> membershipRepository.findByUser_Id(user.getId()).filter(TenantMembership::isActive).isPresent()));
    }
}

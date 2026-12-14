package de.ct.manager.schedule.user;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.Tenants;

/** The accounts as members of the current club: who is one, their roles and rights there and their name. */
@Service
public class MembershipService {

    private final TenantMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final Tenants tenants;

    public MembershipService(TenantMembershipRepository membershipRepository, UserRepository userRepository, Tenants tenants) {
        this.tenants = tenants;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
    }

    /** The membership of the account in the current club; empty if there is none or it ended. */
    @Transactional(readOnly = true)
    public Optional<TenantMembership> find(User user) {
        return user == null || user.isDeleted() ? Optional.empty()
                : membershipRepository.findByUser_Id(user.getId()).filter(TenantMembership::isActive);
    }

    /** Administrator of the current club. */
    @Transactional(readOnly = true)
    public boolean isAdmin(User user) {
        return find(user).filter(TenantMembership::isAdmin).isPresent();
    }

    /** The account with its rights in the current club. */
    @Transactional(readOnly = true)
    public UserDetailsImpl details(User user) {
        return UserDetailsImpl.build(user, find(user).orElse(null));
    }

    /**
     * The same for a session: the Vereinsflieger of a club only vouches for its own members. Its administrators decide who
     * has which e-mail address there, so as soon as clubs share the installation such a session never holds the platform
     * role; super administrators use the admin sign in.
     */
    @Transactional(readOnly = true)
    public UserDetailsImpl details(User user, LoginMethod loginMethod) {
        UserDetailsImpl details = details(user);
        return loginMethod == LoginMethod.VF && tenants.isShared() ? UserDetailsImpl.withoutSuperAdmin(details) : details;
    }

    /** Creates an account that is a plain member of the current club. */
    @Transactional
    public User createAccount(String username, String encodedPassword, String displayName) {
        User user = userRepository.save(new User(username, encodedPassword));
        join(user, displayName);
        return user;
    }

    /**
     * Makes the account a member of the current club. A membership that ended is taken up again as a plain member,
     * without the rights of before; one that exists stays as it is.
     */
    @Transactional
    public TenantMembership join(User user, String displayName) {
        Optional<TenantMembership> existing = membershipRepository.findByUser_Id(user.getId());
        if (existing.filter(TenantMembership::isActive).isPresent()) {
            return existing.get();
        }
        TenantMembership membership = existing.orElseGet(() -> new TenantMembership(user));
        membership.setDeletedAt(null);
        membership.getRoles().add(UserRole.ROLE_USER);
        if (displayName != null) {
            membership.setDisplayName(displayName);
        }
        return membershipRepository.save(membership);
    }

    /** Ends the membership: roles, rights and kiosk PIN go, the name stays for the records of the former member. */
    @Transactional
    public void end(TenantMembership membership) {
        membership.setKioskPin(null);
        membership.getRoles().clear();
        membership.getPermissions().clear();
        membership.setDeletedAt(Instant.now());
        membershipRepository.save(membership);
    }

    /** Keeps the name of the member; without effect for accounts that are no member. */
    @Transactional
    public void rememberName(User user, String displayName) {
        find(user).ifPresent(membership -> {
            membership.setDisplayName(displayName);
            membershipRepository.save(membership);
        });
    }

    /** Which of the accounts are members of the current club. */
    @Transactional(readOnly = true)
    public Set<String> memberIds(Collection<User> users) {
        Set<String> ids = new HashSet<>();
        load(users).stream().filter(TenantMembership::isActive).forEach(membership -> ids.add(membership.getUser().getId()));
        return ids;
    }

    /**
     * The names by account id for people without participant (see {@link TenantMembership#fallbackName()}). Accounts
     * that never were a member of the club have none: nothing about them is shown.
     */
    @Transactional(readOnly = true)
    public Map<String, String> fallbackNames(Collection<User> users) {
        Map<String, String> names = new HashMap<>();
        load(users).forEach(membership -> names.put(membership.getUser().getId(), membership.fallbackName()));
        return names;
    }

    private List<TenantMembership> load(Collection<User> users) {
        List<String> ids = users.stream().filter(Objects::nonNull).map(User::getId).distinct().toList();
        return ids.isEmpty() ? List.of() : membershipRepository.findAllByUser_IdIn(ids);
    }
}

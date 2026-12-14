package de.ct.manager.schedule.platform;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.adminaccess.AdminAccessDtos.InvitationResponse;
import de.ct.manager.schedule.adminaccess.AdminAccessService;
import de.ct.manager.schedule.platform.ModuleService.RevokedRight;
import de.ct.manager.schedule.platform.PlatformAudit.Action;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.InClub;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.Tenants.Status;
import de.ct.manager.schedule.tenant.Tenants.Tenant;
import de.ct.manager.schedule.user.MemberAccounts;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.TenantMembership;
import de.ct.manager.schedule.user.TenantMembershipRepository;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserPermission;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.user.UserService;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The clubs as super administrators manage them: creating, renaming, disabling, inviting the first administrator and
 * planning their deletion ({@link ClubDeletionJob} carries it out).
 * Nothing about members, not even who administers a club: that is the matter of the club. Every work inside a club has its
 * own session ({@link InClub}), as the one of the request belongs to another club or none.
 */
@Service
public class PlatformClubService {

    private final Tenants tenants;
    private final ClubTemplate template;
    private final PlatformAudit audit;
    private final InClub inClub;
    private final TransactionTemplate transaction;
    private final UserRepository userRepository;
    private final TenantMembershipRepository membershipRepository;
    private final MembershipService memberships;
    private final MemberAccounts memberAccounts;
    private final UserService userService;
    private final AdminAccessService adminAccess;
    private final ModuleService modules;
    private final boolean severalClubs;
    private final int deletionGraceDays;

    public PlatformClubService(Tenants tenants, ClubTemplate template, PlatformAudit audit, InClub inClub, PlatformTransactionManager transactionManager,
            UserRepository userRepository, TenantMembershipRepository membershipRepository, MembershipService memberships, MemberAccounts memberAccounts,
            UserService userService, AdminAccessService adminAccess, ModuleService modules, @Value("${app.severalClubs:false}") boolean severalClubs,
            @Value("${app.clubDeletionGraceDays:30}") int deletionGraceDays) {
        this.tenants = tenants;
        this.template = template;
        this.audit = audit;
        this.inClub = inClub;
        this.transaction = new TransactionTemplate(transactionManager);
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.memberships = memberships;
        this.memberAccounts = memberAccounts;
        this.userService = userService;
        this.adminAccess = adminAccess;
        this.modules = modules;
        this.severalClubs = severalClubs;
        this.deletionGraceDays = deletionGraceDays;
    }

    /** {@code administered}: an administrator has signed in to it, from then on they invite others themselves; {@code deletionDueAt}: else {@code null}. */
    public record PlatformClub(String id, String slug, String name, String shortName, Status status, boolean administered, Set<ClubModule> modules,
            Instant deletionDueAt) {
    }

    /**
     * Whether a club can be created: {@code LOCKED} until the installation is released for several clubs
     * ({@code app.severalClubs}), as the former version cannot be restored afterwards; {@code ADMIN_SIGN_IN} in a session
     * that did not come through the admin sign in.
     */
    public enum Creation {
        ALLOWED, LOCKED, ADMIN_SIGN_IN
    }

    /** {@code deletionGraceDays} {@code null}: deletions cannot be planned in this session, only after the admin sign in. */
    public record PlatformClubs(List<PlatformClub> clubs, Creation creation, Integer deletionGraceDays) {
    }

    public record NewClub(@NotBlank @Size(max = 100) String name, @NotBlank @Size(max = 30) String shortName,
            @NotBlank @Size(max = 50) @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*") String slug) {
    }

    public record ClubNames(@NotBlank @Size(max = 100) String name, @NotBlank @Size(max = 30) String shortName) {
    }

    public record StatusRequest(@NotNull Boolean active) {
    }

    /** The name of the club typed in, so that nobody deletes the wrong one. */
    public record DeletionRequest(@NotBlank @Size(max = 100) String name) {
    }

    public record AdminRequest(@NotBlank @Size(max = 50) @Email String username) {
    }

    /** {@code invitation} {@code null}: the caller made themselves administrator and has their access already. */
    public record AdminInvited(PlatformClubs clubs, InvitationResponse invitation) {
    }

    public record ModulesRequest(@NotNull Set<@NotNull ClubModule> modules) {
    }

    /** How many members of the club lose the right; not who, see {@link PlatformAudit}. */
    public record LostRight(UserPermission permission, int members) {
    }

    public PlatformClubs list(LoginMethod loginMethod) {
        List<PlatformClub> clubs = tenants.all().stream().map(club -> new PlatformClub(club.tenant().id(), club.tenant().slug(), club.tenant().name(),
                club.tenant().shortName(), club.status(), inClub.call(club.tenant().id(), this::isAdministered),
                tenants.modules(club.tenant().id()), club.deletionDueAt())).toList();
        return new PlatformClubs(clubs, creation(loginMethod), loginMethod == LoginMethod.ADMIN ? deletionGraceDays : null);
    }

    private Creation creation(LoginMethod loginMethod) {
        return !severalClubs ? Creation.LOCKED : loginMethod != LoginMethod.ADMIN ? Creation.ADMIN_SIGN_IN : Creation.ALLOWED;
    }

    /** In the current club. */
    private boolean isAdministered() {
        return membershipRepository.findAllByDeletedAtIsNull().stream().anyMatch(membership -> membership.isAdmin() && !membership.isPending());
    }

    /** With every module and the defaults of {@link ClubTemplate}; {@code 409} for a name or short address that is taken. */
    public PlatformClubs create(NewClub request, String caller, LoginMethod loginMethod) {
        if (creation(loginMethod) == Creation.LOCKED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Not released for several clubs");
        }
        requireAdminSignIn(loginMethod);
        String id = UUID.randomUUID().toString();
        String name = request.name().trim();
        inClub(id, () -> {
            requireFreeName(name, id);
            if (tenants.isSlugTaken(request.slug())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Another club has this short address");
            }
            tenants.create(id, request.slug(), name, request.shortName().trim());
            tenants.setModules(id, EnumSet.allOf(ClubModule.class));
            template.apply();
            audit.record(Action.CLUB_CREATED, caller, id, request.slug());
            return null;
        });
        return list(loginMethod);
    }

    public PlatformClubs rename(String id, ClubNames request, String caller, LoginMethod loginMethod) {
        Tenant club = find(id).tenant();
        String name = request.name().trim();
        String shortName = request.shortName().trim();
        inClub(id, () -> {
            requireFreeName(name, id);
            tenants.rename(id, name, shortName);
            audit.record(Action.CLUB_RENAMED, caller, id, club.name() + " → " + name + " (" + shortName + ")");
            return null;
        });
        return list(loginMethod);
    }

    /**
     * A disabled club keeps its data, but nobody gets in and no job runs for it. {@code 409} for the last active one
     * (nobody could sign in any more) and for one about to be deleted.
     */
    public PlatformClubs setActive(String id, boolean active, String caller, LoginMethod loginMethod) {
        Status status = find(id).status();
        if (status == Status.DELETION_PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The club is about to be deleted");
        }
        if (active == (status == Status.ACTIVE)) {
            return list(loginMethod);
        }
        if (active) {
            requireAdminSignIn(loginMethod);
        } else if (tenants.activeIds().size() == 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The last active club");
        }
        inClub(id, () -> {
            tenants.setStatus(id, active ? Status.ACTIVE : Status.DISABLED);
            audit.record(active ? Action.CLUB_ENABLED : Action.CLUB_DISABLED, caller, id, null);
            return null;
        });
        return list(loginMethod);
    }

    /**
     * The club goes for good once the grace period is over. Only a disabled one ({@code 409}), so there always is another
     * active club, and only after the admin sign in, the strongest proof of who is there.
     */
    public PlatformClubs planDeletion(String id, DeletionRequest request, String caller, LoginMethod loginMethod) {
        Tenant club = find(id).tenant();
        requireAdminSignIn(loginMethod);
        if (!club.name().equalsIgnoreCase(request.name().trim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not the name of the club");
        }
        inClub(id, () -> {
            if (!tenants.planDeletion(id, Instant.now().plus(Duration.ofDays(deletionGraceDays)))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The club is not disabled");
            }
            audit.record(Action.CLUB_DELETION_PLANNED, caller, id, null);
            return null;
        });
        return list(loginMethod);
    }

    /** The club is disabled again; {@code 409} if there was nothing to take back. */
    public PlatformClubs cancelDeletion(String id, String caller, LoginMethod loginMethod) {
        find(id);
        inClub(id, () -> {
            if (!tenants.cancelDeletion(id)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The club is not about to be deleted");
            }
            audit.record(Action.CLUB_DELETION_CANCELLED, caller, id, null);
            return null;
        });
        return list(loginMethod);
    }

    /**
     * Makes the e-mail address the first administrator of the club and answers the one-time link for their admin access.
     * Until one has arrived it can be repeated, also with another address: the one before is no member any more then. With
     * an administrator {@code 409}: from there on the club decides itself. The link never resets an access somebody already
     * has (of another club), they sign in with it instead.
     */
    public AdminInvited inviteAdministrator(String id, AdminRequest request, UserDetailsImpl caller, LoginMethod loginMethod) {
        if (find(id).status() != Status.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The club is not active");
        }
        InvitationResponse invitation = inClub(id, () -> {
            if (isAdministered()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The club has an administrator");
            }
            String username = userRepository.findFirstByUsernameIgnoreCaseAndDeletedAtIsNull(request.username().trim()).map(User::getUsername).orElse(request.username().trim());
            membershipRepository.findAllByDeletedAtIsNull().stream()
                    .filter(membership -> membership.isAdmin() && !membership.getUser().getUsername().equals(username)).forEach(userService::withdraw);
            memberAccounts.add(username, null);
            User user = userRepository.findByUsername(username).orElseThrow();
            TenantMembership membership = memberships.find(user).orElseThrow();
            membership.getRoles().add(UserRole.ROLE_ADMIN);
            boolean self = username.equals(caller.getUsername());
            if (user.isSuperAdmin()) {
                // their access opens every club
                membership.setPending(false);
            }
            membershipRepository.saveAndFlush(membership);
            audit.record(Action.ADMIN_INVITED, caller.getUsername(), id, username);
            return self ? null : adminAccess.inviteFirstAdministrator(user.getId(), caller);
        });
        return new AdminInvited(list(loginMethod), invitation);
    }

    /** The rights that go with the modules the club would lose. */
    public List<LostRight> previewModules(String id, ModulesRequest request) {
        find(id);
        return toLostRights(inClub(id, () -> modules.rightsLostWith(request.modules())));
    }

    public PlatformClubs setModules(String id, ModulesRequest request, String caller, LoginMethod loginMethod) {
        find(id);
        inClub(id, () -> {
            Set<ClubModule> before = tenants.modules(id);
            List<RevokedRight> revoked = modules.setModules(request.modules());
            String changes = Stream.concat(request.modules().stream().filter(module -> !before.contains(module)).sorted().map(module -> "+" + module),
                    before.stream().filter(module -> !request.modules().contains(module)).map(module -> "-" + module)).collect(Collectors.joining(" "));
            if (!changes.isEmpty()) {
                audit.record(Action.MODULES_CHANGED, caller, id, changes);
            }
            revoked.forEach(right -> audit.record(Action.RIGHT_REVOKED, caller, id,
                    userRepository.findById(right.userId()).map(User::getUsername).orElse("") + " " + right.permission()));
            return null;
        });
        return list(loginMethod);
    }

    private static List<LostRight> toLostRights(List<RevokedRight> rights) {
        Map<UserPermission, Integer> members = new EnumMap<>(UserPermission.class);
        rights.forEach(right -> members.merge(right.permission(), 1, Integer::sum));
        return members.entrySet().stream().map(entry -> new LostRight(entry.getKey(), entry.getValue())).toList();
    }

    private Tenants.ManagedTenant find(String id) {
        return tenants.all().stream().filter(club -> club.tenant().id().equals(id)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Club not found"));
    }

    /**
     * With several active clubs the Vereinsflieger of one no longer opens the platform. Whoever adds one has just proved to
     * have an access that still does, so the platform cannot be left without anybody getting in.
     */
    private static void requireAdminSignIn(LoginMethod loginMethod) {
        if (loginMethod != LoginMethod.ADMIN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only after the admin sign in");
        }
    }

    private void requireFreeName(String name, String exceptId) {
        if (tenants.isNameTaken(name, exceptId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Another club has this name");
        }
    }

    private <T> T inClub(String id, Supplier<T> work) {
        return inClub.call(id, () -> transaction.execute(status -> work.get()));
    }
}

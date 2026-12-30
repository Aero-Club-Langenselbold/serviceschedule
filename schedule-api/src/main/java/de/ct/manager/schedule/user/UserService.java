package de.ct.manager.schedule.user;

import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.adminaccess.AdminInvitationRepository;
import de.ct.manager.schedule.authentication.AccountClubs;
import de.ct.manager.schedule.authentication.JwtResponse;
import de.ct.manager.schedule.achievement.UserAchievementRepository;
import de.ct.manager.schedule.event.ActivityService;
import de.ct.manager.schedule.flightprep.planning.FlightRouteService;
import de.ct.manager.schedule.notification.UserNotificationRepository;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.security.JwtUtils.ClubWork;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.CurrentTenant;
import de.ct.manager.schedule.tenant.ModuleAccess;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final MembershipService memberships;
    private final TenantMembershipRepository membershipRepository;
    private final ParticipantRepository participantRepository;
    private final JwtUtils jwtUtils;
    private final PasswordEncoder passwordEncoder;
    private final UserNotificationRepository notificationRepository;
    private final UserAchievementRepository achievementRepository;
    private final AchievementService achievements;
    private final AdminInvitationRepository invitationRepository;
    private final ModuleAccess modules;
    private final AccountClubs accountClubs;
    private final CurrentTenant currentTenant;
    private final VFApiKeyStore vfApiKeyStore;
    private final MemberAccounts memberAccounts;
    private final ActivityService activities;
    private final FlightRouteService routes;

    public UserService(UserRepository userRepository, MembershipService memberships, TenantMembershipRepository membershipRepository, ParticipantRepository participantRepository, JwtUtils jwtUtils,
            PasswordEncoder passwordEncoder, UserNotificationRepository notificationRepository, UserAchievementRepository achievementRepository, AchievementService achievements,
            AdminInvitationRepository invitationRepository, ModuleAccess modules, AccountClubs accountClubs, CurrentTenant currentTenant, VFApiKeyStore vfApiKeyStore,
            MemberAccounts memberAccounts, ActivityService activities, FlightRouteService routes) {
        this.routes = routes;
        this.activities = activities;
        this.memberAccounts = memberAccounts;
        this.userRepository = userRepository;
        this.memberships = memberships;
        this.membershipRepository = membershipRepository;
        this.participantRepository = participantRepository;
        this.jwtUtils = jwtUtils;
        this.passwordEncoder = passwordEncoder;
        this.notificationRepository = notificationRepository;
        this.achievementRepository = achievementRepository;
        this.achievements = achievements;
        this.invitationRepository = invitationRepository;
        this.modules = modules;
        this.accountClubs = accountClubs;
        this.currentTenant = currentTenant;
        this.vfApiKeyStore = vfApiKeyStore;
    }

    @Transactional
    public UserSettings getSettings(String username) {
        User user = findByUsername(username);
        return toSettings(user, memberships.find(user).orElse(null));
    }

    /**
     * Stores the kiosk PIN of the member in the current club, hashed like a password; it cannot be read back, not even
     * by its owner.
     */
    @Transactional
    public UserSettings setKioskPin(String username, String pin) {
        User user = findByUsername(username);
        TenantMembership membership = findMembership(user);
        membership.setKioskPin(passwordEncoder.encode(pin));
        achievements.award(user, Achievements.KIOSK_PIN_SET);
        log.info("User {} set their kiosk PIN", username);
        return toSettings(user, membershipRepository.save(membership));
    }

    @Transactional
    public UserSettings deleteKioskPin(String username) {
        User user = findByUsername(username);
        TenantMembership membership = findMembership(user);
        membership.setKioskPin(null);
        log.info("User {} removed their kiosk PIN", username);
        return toSettings(user, membershipRepository.save(membership));
    }

    /** For the kiosk mode: whether the PIN is the one the user set in the current club. */
    public boolean matchesKioskPin(User user, String pin) {
        String hash = memberships.find(user).map(TenantMembership::getKioskPin).orElse(null);
        return hash != null && pin != null && passwordEncoder.matches(pin, hash);
    }

    /** Off: no notification reaches the account by WhatsApp any more, whatever club it comes from. */
    @Transactional
    public UserSettings setWhatsAppNotifications(String username, boolean enabled) {
        User user = findByUsername(username);
        user.setWhatsAppNotifications(enabled);
        return toSettings(userRepository.save(user), memberships.find(user).orElse(null));
    }

    private User findByUsername(String username) {
        return userRepository.findByUsername(username).orElseThrow(UserService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
    }

    /** Only for the account itself in its own session: nobody else in the club may learn about the platform role. */
    @Transactional
    public boolean isSuperAdmin(String username) {
        return findByUsername(username).isSuperAdmin();
    }

    private static UserSettings toSettings(User user, TenantMembership membership) {
        return new UserSettings(user.getUsername(), membership != null && membership.getKioskPin() != null, false, user.isWhatsAppNotifications(), false);
    }

    public Page<UserOverview> getUsers(Pageable pageable, String search) {
        Page<User> users = search == null || search.isBlank()
                ? userRepository.findMembers(pageable)
                : userRepository.findMembers(pageable, search);

        List<String> usernames = users.map(User::getUsername).getContent();
        Map<String, Participant> participants = participantRepository.findAllByEmailIn(usernames).stream()
                .collect(Collectors.toMap(Participant::getEmail, Function.identity(), (first, second) -> first));

        Map<String, TenantMembership> membershipsByUser = membershipRepository.findAllByUser_IdIn(users.map(User::getId).getContent()).stream()
                .collect(Collectors.toMap(membership -> membership.getUser().getId(), Function.identity()));

        return users.map(user -> toOverview(membershipsByUser.get(user.getId()), participants.get(user.getUsername())));
    }

    /** The administrators of the club, by username. */
    public List<UserOverview> getAdmins() {
        List<User> users = userRepository.findMembersWithRole(UserRole.ROLE_ADMIN);
        Map<String, Participant> participants = participantRepository.findAllByEmailIn(users.stream().map(User::getUsername).toList()).stream()
                .collect(Collectors.toMap(Participant::getEmail, Function.identity(), (first, second) -> first));
        return membershipRepository.findAllByUser_IdIn(users.stream().map(User::getId).toList()).stream()
                .map(membership -> toOverview(membership, participants.get(membership.getUser().getUsername())))
                .sorted(Comparator.comparing(UserOverview::getUsername)).toList();
    }

    /**
     * Adds a member or an administrator by e-mail address, before they signed in for the first time
     * ({@link MemberAccounts#add}; {@code 409} who is one already). Members have to be in the member list ({@code 400}; the
     * others would be removed at night) and sign in through Vereinsflieger or register with their key. Administrators
     * need neither, they set up their access with a link ({@code AdminAccessService#invite}).
     */
    @Transactional
    public UserOverview addUser(AddUserRequest request, String addedBy) {
        Optional<Participant> participant = linkedParticipant(request.username().trim());
        if (participant.isEmpty() && !request.admin()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not in the member list");
        }
        String username = participant.map(Participant::getEmail).orElse(request.username().trim());
        TenantMembership membership = memberAccounts.add(username, participant.map(Participant::getFullname).orElse(null))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Already a user of the club"));
        if (request.admin()) {
            membership.getRoles().add(UserRole.ROLE_ADMIN);
        }
        log.info("User {} added {}{}", addedBy, username, request.admin() ? " as administrator" : "");
        return toOverview(membershipRepository.save(membership), participant.orElse(null));
    }

    /** The rights of the modules the club uses. */
    public List<UserPermission> getGrantablePermissions() {
        Set<ClubModule> active = modules.active();
        return Arrays.stream(UserPermission.values()).filter(permission -> permission.isGrantable(active)).toList();
    }

    @Transactional
    public UserOverview updatePermissions(String id, Set<UserPermission> permissions, String changedBy) {
        TenantMembership membership = findMember(id);
        if (!getGrantablePermissions().containsAll(permissions)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The club does not use the module of the right");
        }
        // whoever registers proves it with a key the administrators of the members can read: not for an account with rights
        if (membership.isPending() && !permissions.isEmpty() && !vfApiKeyStore.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The member has to register first");
        }
        membership.setPermissions(new HashSet<>(permissions));
        TenantMembership saved = membershipRepository.save(membership);
        log.info("User {} set permissions of {} to {}", changedBy, saved.getUser().getUsername(), permissions);

        return toOverview(saved, participantRepository.findByEmail(saved.getUser().getUsername()).orElse(null));
    }

    /**
     * Sets the assignable roles of a member (see {@link UserRole#assignable()}); ROLE_USER stays as it is, and a member
     * left without any role gets ROLE_USER. Administrators cannot take away their own administrator role, so there is
     * always one left. ROLE_SUPER_ADMIN is no role of the club and not touched here (see {@link #grantSuperAdmin}).
     */
    @Transactional
    public UserOverview updateRoles(String id, Set<UserRole> roles, String changedBy) {
        TenantMembership membership = findMember(id);
        String username = membership.getUser().getUsername();
        if (username.equals(changedBy) && membership.isAdmin() && !roles.contains(UserRole.ROLE_ADMIN)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot revoke your own administrator role");
        }
        Set<UserRole> wanted = roles.stream().filter(UserRole.assignable()::contains).collect(Collectors.toCollection(HashSet::new));
        if (membership.getRoles().contains(UserRole.ROLE_USER) || wanted.isEmpty()) {
            wanted.add(UserRole.ROLE_USER);
        }
        membership.setRoles(wanted);
        TenantMembership saved = membershipRepository.save(membership);
        log.info("User {} set roles of {} to {}", changedBy, username, wanted);

        return toOverview(saved, participantRepository.findByEmail(username).orElse(null));
    }

    /** {@code token} is the session of the administrator: how they signed in is kept for the way back. */
    public JwtResponse impersonate(String id, String impersonator, String token) {
        TenantMembership membership = findMember(id);
        User target = membership.getUser();
        if (target.getUsername().equals(impersonator)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot impersonate yourself");
        }
        if (membership.isAdmin() || target.isSuperAdmin()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot impersonate an administrator");
        }
        log.info("User {} started impersonating {}", impersonator, target.getUsername());

        UserDetailsImpl details = UserDetailsImpl.build(target, membership);
        ClubWork work = token == null ? null : jwtUtils.getClubWork(token);
        if (work != null) {
            return JwtResponse.ofClubWork(jwtUtils.generateImpersonationToken(details, impersonator, jwtUtils.getLoginMethod(token), work), details, impersonator);
        }
        return JwtResponse.of(jwtUtils.generateImpersonationToken(details, impersonator, jwtUtils.getLoginMethod(token)), details, impersonator);
    }

    public JwtResponse stopImpersonation(String token) {
        String impersonator = token == null ? null : jwtUtils.getImpersonatorFromJwtToken(token);
        if (impersonator == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not impersonating anyone");
        }

        ClubWork work = jwtUtils.getClubWork(token);
        if (work != null) {
            // back to working as the club; that they still are super administrator was checked for this very request
            UserDetailsImpl details = UserDetailsImpl.clubWorker(findByUsername(impersonator));
            return JwtResponse.ofClubWork(jwtUtils.generateClubWorkToken(work, jwtUtils.getLoginMethod(token)), details, null);
        }

        // The administrator gets a fresh token, so they must still exist and still be an administrator.
        User admin = userRepository.findByUsername(impersonator)
                .filter(memberships::isAdmin)
                .orElseThrow(() -> new AccessDeniedException("Impersonator is no longer an administrator"));
        log.info("User {} stopped impersonating", impersonator);

        LoginMethod loginMethod = jwtUtils.getLoginMethod(token);
        UserDetailsImpl details = memberships.details(admin, loginMethod);
        return JwtResponse.of(jwtUtils.generateJwtToken(details, loginMethod), details, null);
    }

    /**
     * Deletes a user on the users page: they are no member of the club any more, see {@link #remove}. Administrators cannot
     * delete themselves nor other administrators (take the role away first). That somebody is a super administrator is not
     * told: they leave the club like everybody else and keep the platform. A user with a participant may be deleted too; with the Vereinsflieger login they get a new
     * account on their next sign in.
     */
    @Transactional
    public void deleteUser(String id, String deletedBy) {
        TenantMembership membership = findMember(id);
        User user = membership.getUser();
        if (user.getUsername().equals(deletedBy)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot delete yourself");
        }
        if (membership.isAdmin()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot delete an administrator");
        }
        String username = user.getUsername();
        remove(membership);
        log.info("User {} deleted user {}", deletedBy, username);
    }

    /** Takes an administrator back who was invited and never came, in the current club. */
    @Transactional
    public void withdraw(TenantMembership membership) {
        remove(membership);
    }

    /**
     * Removes the users whose participant no longer exists (participants with status INACTIVE still count).
     * Administrators are kept, so the club cannot lose its last one; super administrators as well. Users that keep their participant get
     * the current participant name as display name, which their records show once they are gone.
     *
     * @return the number of deleted users
     */
    @Transactional
    public int deleteUsersWithoutParticipant() {
        int deleted = 0;
        for (TenantMembership membership : membershipRepository.findAllByDeletedAtIsNull()) {
            User user = membership.getUser();
            Optional<Participant> participant = linkedParticipant(user.getUsername());
            if (participant.isPresent()) {
                if (!participant.get().getFullname().equals(membership.getDisplayName())) {
                    membership.setDisplayName(participant.get().getFullname());
                    membershipRepository.save(membership);
                }
            } else if (!membership.isAdmin() && !user.isSuperAdmin()) {
                String username = user.getUsername();
                remove(membership);
                deleted++;
                log.info("Deleted user {}: no participant linked any more", username);
            }
        }
        return deleted;
    }

    /** The participant a user is linked to: same e-mail address, compared ignoring case. */
    public Optional<Participant> linkedParticipant(String username) {
        return username == null ? Optional.empty() : participantRepository.findFirstByEmailIgnoreCase(username);
    }

    /**
     * Ends the membership with everything personal in this club. The account only goes with the last one: somebody who
     * belongs to another club (also one that is disabled) or administers the platform keeps it. Nobody is told which of
     * both happened.
     */
    private void remove(TenantMembership membership) {
        User user = membership.getUser();
        boolean keepAccount = user.isSuperAdmin() || accountClubs.belongsToAnotherClub(user);
        linkedParticipant(user.getUsername()).ifPresent(participant -> membership.setDisplayName(participant.getFullname()));
        notificationRepository.deleteAllOfUser(user, currentTenant.id());
        invitationRepository.deleteOpenOfUserIn(user, currentTenant.id());
        // trophies are personal; removing them keeps the rarity based on the users that are left
        achievementRepository.deleteAllOfUser(user);
        activities.forget(user);
        routes.forget(user);
        memberships.end(membership);
        if (!keepAccount) {
            notificationRepository.deleteAllOfUserWithoutClub(user);
            anonymize(user);
        }
    }

    /**
     * The club is about to be deleted with its memberships: the accounts of its members go like in {@link #remove}, unless
     * they belong to another club or administer the platform. Returns how many.
     */
    @Transactional
    public int anonymizeAccountsOnlyHere() {
        List<User> leaving = membershipRepository.findAllByDeletedAtIsNull().stream().map(TenantMembership::getUser)
                .filter(user -> !user.isSuperAdmin() && !accountClubs.belongsToAnotherClub(user)).toList();
        leaving.forEach(user -> {
            notificationRepository.deleteAllOfUserWithoutClub(user);
            anonymize(user);
        });
        userRepository.flush();
        return leaving.size();
    }

    /**
     * Accounts are never removed from the database, so whatever they recorded (checklists, winch book, maintenance,
     * comments …) keeps its author, with the name of the membership. The row loses everything personal and can no longer
     * sign in.
     */
    private void anonymize(User user) {
        // 32 hex characters + domain fit the 50 characters of the column; .invalid can never be a real address
        user.setUsername(user.getId().replace("-", "") + "@deleted.invalid");
        user.setPassword(MembershipService.unusablePassword());
        user.setTotpSecret(null);
        user.setTotpLastStep(null);
        invitationRepository.deleteAllOfUser(user);
        user.setDeletedAt(Instant.now());
        userRepository.save(user);
    }

    /** The membership of an account in the current club; {@code 404} also for accounts of other clubs. */
    private TenantMembership findMember(String userId) {
        return userRepository.findByIdAndDeletedAtIsNull(userId).map(this::findMembership).orElseThrow(UserService::notFound);
    }

    private TenantMembership findMembership(User user) {
        return memberships.find(user).orElseThrow(UserService::notFound);
    }

    /** An account of the platform, whatever clubs it belongs to. */
    private User findAccount(String id) {
        return userRepository.findByIdAndDeletedAtIsNull(id).orElseThrow(UserService::notFound);
    }

    /** The super administrators, ordered by username. */
    public List<SuperAdmin> getSuperAdmins() {
        List<User> users = userRepository.findAllBySuperAdminIsTrueAndDeletedAtIsNull();
        Map<String, Participant> participants = participantRepository.findAllByEmailIn(users.stream().map(User::getUsername).toList()).stream()
                .collect(Collectors.toMap(Participant::getEmail, Function.identity(), (first, second) -> first));
        Map<String, String> fallbackNames = memberships.fallbackNames(users);
        return users.stream()
                .map(user -> new SuperAdmin(user.getId(), user.getUsername(),
                        participants.containsKey(user.getUsername()) ? participants.get(user.getUsername()).getFullname()
                                : fallbackNames.getOrDefault(user.getId(), user.getUsername())))
                .sorted(Comparator.comparing(SuperAdmin::username))
                .toList();
    }

    /** Makes an account a super administrator (idempotent); deleted or unknown accounts are {@code 404}. */
    @Transactional
    public List<SuperAdmin> grantSuperAdmin(String id, String grantedBy) {
        User user = findAccount(id);
        if (!user.isSuperAdmin()) {
            user.setSuperAdmin(true);
            userRepository.save(user);
            log.info("User {} made {} a super administrator", grantedBy, user.getUsername());
        }
        return getSuperAdmins();
    }

    /**
     * Takes the role away (idempotent). The last super administrator keeps it ({@code 400}), so the platform cannot be
     * left without one; only super administrators call this, so that is always the caller themselves.
     */
    @Transactional
    public List<SuperAdmin> revokeSuperAdmin(String id, String revokedBy) {
        User user = findAccount(id);
        if (user.isSuperAdmin()) {
            if (userRepository.findAllBySuperAdminIsTrueAndDeletedAtIsNull().size() <= 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot revoke the last super administrator");
            }
            user.setSuperAdmin(false);
            // a member who only held the platform role would be left without any
            memberships.find(user).filter(membership -> membership.getRoles().isEmpty()).ifPresent(membership -> {
                membership.getRoles().add(UserRole.ROLE_USER);
                membershipRepository.save(membership);
            });
            userRepository.save(user);
            log.info("User {} revoked the super administrator role of {}", revokedBy, user.getUsername());
        }
        return getSuperAdmins();
    }

    /**
     * Gives the role to the account of the e-mail address while nobody holds it (empty installations, see
     * {@code app.bootstrapSuperAdmin}); without effect as soon as there is a super administrator.
     */
    @Transactional
    public boolean bootstrapSuperAdmin(String username) {
        if (username == null || username.isBlank() || !userRepository.findAllBySuperAdminIsTrueAndDeletedAtIsNull().isEmpty()) {
            return false;
        }
        Optional<User> user = userRepository.findFirstByUsernameIgnoreCaseAndDeletedAtIsNull(username.trim());
        if (user.isEmpty()) {
            log.warn("app.bootstrapSuperAdmin: no account {} yet, no super administrator granted", username);
            return false;
        }
        user.get().setSuperAdmin(true);
        userRepository.save(user.get());
        log.warn("app.bootstrapSuperAdmin: {} is the first super administrator", user.get().getUsername());
        return true;
    }

    /** A super administrator as listed on the platform: no further data of the account. */
    public record SuperAdmin(String id, String username, String name) {
    }

    /** The roles of the club only: that somebody is a super administrator is not shown to the administrators of the club. */
    private static UserOverview toOverview(TenantMembership membership, Participant participant) {
        User user = membership.getUser();
        return new UserOverview(
                user.getId(),
                user.getUsername(),
                participant != null ? participant.getFullname() : null,
                membership.getRoles().stream().map(UserRole::name).sorted().toList(),
                membership.getPermissions().stream().map(UserPermission::name).sorted().toList(),
                membership.isPending());
    }
}

package de.ct.manager.schedule.user;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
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
import de.ct.manager.schedule.authentication.JwtResponse;
import de.ct.manager.schedule.achievement.UserAchievementRepository;
import de.ct.manager.schedule.notification.UserNotificationRepository;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.security.JwtUtils;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final ParticipantRepository participantRepository;
    private final JwtUtils jwtUtils;
    private final PasswordEncoder passwordEncoder;
    private final UserNotificationRepository notificationRepository;
    private final UserAchievementRepository achievementRepository;
    private final AchievementService achievements;
    private final AdminInvitationRepository invitationRepository;

    public UserService(UserRepository userRepository, RoleRepository roleRepository, ParticipantRepository participantRepository, JwtUtils jwtUtils,
            PasswordEncoder passwordEncoder, UserNotificationRepository notificationRepository, UserAchievementRepository achievementRepository, AchievementService achievements,
            AdminInvitationRepository invitationRepository) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.participantRepository = participantRepository;
        this.jwtUtils = jwtUtils;
        this.passwordEncoder = passwordEncoder;
        this.notificationRepository = notificationRepository;
        this.achievementRepository = achievementRepository;
        this.achievements = achievements;
        this.invitationRepository = invitationRepository;
    }

    public UserSettings getSettings(String username) {
        return toSettings(findByUsername(username));
    }

    /** Stores the kiosk PIN hashed like a password; it cannot be read back, not even by its owner. */
    @Transactional
    public UserSettings setKioskPin(String username, String pin) {
        User user = findByUsername(username);
        user.setKioskPin(passwordEncoder.encode(pin));
        achievements.award(user, Achievements.KIOSK_PIN_SET);
        log.info("User {} set their kiosk PIN", username);
        return toSettings(userRepository.save(user));
    }

    @Transactional
    public UserSettings deleteKioskPin(String username) {
        User user = findByUsername(username);
        user.setKioskPin(null);
        log.info("User {} removed their kiosk PIN", username);
        return toSettings(userRepository.save(user));
    }

    /** For the kiosk mode: whether the PIN is the one the user set. */
    public boolean matchesKioskPin(User user, String pin) {
        return user.getKioskPin() != null && pin != null && passwordEncoder.matches(pin, user.getKioskPin());
    }

    private User findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private static UserSettings toSettings(User user) {
        return new UserSettings(user.getUsername(), user.getKioskPin() != null);
    }

    public Page<UserOverview> getUsers(Pageable pageable, String search) {
        Page<User> users = search == null || search.isBlank()
                ? userRepository.findAllByDeletedAtIsNull(pageable)
                : userRepository.findAll(pageable, search);

        List<String> usernames = users.map(User::getUsername).getContent();
        Map<String, Participant> participants = participantRepository.findAllByEmailIn(usernames).stream()
                .collect(Collectors.toMap(Participant::getEmail, Function.identity(), (first, second) -> first));

        return users.map(user -> toOverview(user, participants.get(user.getUsername())));
    }

    @Transactional
    public UserOverview updatePermissions(String id, Set<UserPermission> permissions, String changedBy) {
        User user = findUser(id);
        user.setPermissions(new HashSet<>(permissions));
        User saved = userRepository.save(user);
        log.info("User {} set permissions of {} to {}", changedBy, saved.getUsername(), permissions);

        return toOverview(saved, participantRepository.findByEmail(saved.getUsername()).orElse(null));
    }

    /**
     * Sets the assignable roles of a user (see {@link UserRole#assignable()}); ROLE_USER stays as it is, and a user left
     * without any role gets ROLE_USER. Administrators cannot take away their own administrator role, so there is always one left.
     * ROLE_SUPER_ADMIN is not assignable here and stays as it is (see {@link #grantSuperAdmin}).
     */
    @Transactional
    public UserOverview updateRoles(String id, Set<UserRole> roles, String changedBy) {
        User user = findUser(id);
        if (user.getUsername().equals(changedBy) && isAdmin(user) && !roles.contains(UserRole.ROLE_ADMIN)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot revoke your own administrator role");
        }
        Set<UserRole> wanted = roles.stream().filter(UserRole.assignable()::contains).collect(Collectors.toCollection(HashSet::new));
        if (user.getRoles().stream().anyMatch(role -> role.getName() == UserRole.ROLE_USER) || wanted.isEmpty()) {
            wanted.add(UserRole.ROLE_USER);
        }
        if (isSuperAdmin(user)) {
            wanted.add(UserRole.ROLE_SUPER_ADMIN);
        }
        user.setRoles(wanted.stream().map(this::findOrCreateRole).collect(Collectors.toCollection(HashSet::new)));
        User saved = userRepository.save(user);
        log.info("User {} set roles of {} to {}", changedBy, saved.getUsername(), wanted);

        return toOverview(saved, participantRepository.findByEmail(saved.getUsername()).orElse(null));
    }

    /** Roles are reference data seeded by migrations; a missing one is created rather than failing. */
    private Role findOrCreateRole(UserRole name) {
        return roleRepository.findByName(name).orElseGet(() -> {
            Role role = new Role();
            role.setName(name);
            return roleRepository.save(role);
        });
    }

    /** {@code token} is the session of the administrator: how they signed in is kept for the way back. */
    public JwtResponse impersonate(String id, String impersonator, String token) {
        User target = findUser(id);
        if (target.getUsername().equals(impersonator)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot impersonate yourself");
        }
        if (isAdmin(target) || isSuperAdmin(target)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot impersonate an administrator");
        }
        log.info("User {} started impersonating {}", impersonator, target.getUsername());

        UserDetailsImpl details = UserDetailsImpl.build(target);
        return JwtResponse.of(jwtUtils.generateImpersonationToken(details, impersonator, jwtUtils.getLoginMethod(token)), details, impersonator);
    }

    public JwtResponse stopImpersonation(String token) {
        String impersonator = token == null ? null : jwtUtils.getImpersonatorFromJwtToken(token);
        if (impersonator == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not impersonating anyone");
        }

        // The administrator gets a fresh token, so they must still exist and still be an administrator.
        User admin = userRepository.findByUsername(impersonator)
                .filter(UserService::isAdmin)
                .orElseThrow(() -> new AccessDeniedException("Impersonator is no longer an administrator"));
        log.info("User {} stopped impersonating", impersonator);

        UserDetailsImpl details = UserDetailsImpl.build(admin);
        return JwtResponse.of(jwtUtils.generateJwtToken(details, jwtUtils.getLoginMethod(token)), details, null);
    }

    /**
     * Deletes a user on the users page. Administrators cannot delete themselves nor other administrators (take the
     * role away first). A user with a participant may be deleted too; with the Vereinsflieger login they get a new
     * account on their next sign in.
     */
    @Transactional
    public void deleteUser(String id, String deletedBy) {
        User user = findUser(id);
        if (user.getUsername().equals(deletedBy)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot delete yourself");
        }
        if (isAdmin(user) || isSuperAdmin(user)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot delete an administrator");
        }
        String username = user.getUsername();
        anonymize(user);
        log.info("User {} deleted user {}", deletedBy, username);
    }

    /**
     * Removes the users whose participant no longer exists (participants with status INACTIVE still count).
     * Administrators and super administrators are kept, so the app cannot lose its last one. Users that keep their participant get
     * the current participant name as display name, which their records show once they are gone.
     *
     * @return the number of deleted users
     */
    @Transactional
    public int deleteUsersWithoutParticipant() {
        int deleted = 0;
        for (User user : userRepository.findAllByDeletedAtIsNull()) {
            Optional<Participant> participant = linkedParticipant(user.getUsername());
            if (participant.isPresent()) {
                if (!participant.get().getFullname().equals(user.getDisplayName())) {
                    user.setDisplayName(participant.get().getFullname());
                    userRepository.save(user);
                }
            } else if (!isAdmin(user) && !isSuperAdmin(user)) {
                String username = user.getUsername();
                anonymize(user);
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
     * Users are never removed from the database, so whatever they recorded (checklists, winch book, maintenance,
     * comments …) keeps its author. The row loses everything personal except the name and can no longer sign in.
     */
    private void anonymize(User user) {
        linkedParticipant(user.getUsername()).ifPresent(participant -> user.setDisplayName(participant.getFullname()));
        notificationRepository.deleteAllOfUser(user);
        // trophies are personal; removing them keeps the rarity based on the users that are left
        achievementRepository.deleteAllOfUser(user);
        // 32 hex characters + domain fit the 50 characters of the column; .invalid can never be a real address
        user.setUsername(user.getId().replace("-", "") + "@deleted.invalid");
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setKioskPin(null);
        user.setTotpSecret(null);
        user.setTotpLastStep(null);
        invitationRepository.deleteAllOfUser(user);
        user.getRoles().clear();
        user.getPermissions().clear();
        user.setDeletedAt(Instant.now());
        userRepository.save(user);
    }

    private User findUser(String id) {
        return userRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    public static boolean isAdmin(User user) {
        return user.getRoles().stream().anyMatch(role -> role.getName() == UserRole.ROLE_ADMIN);
    }

    public static boolean isSuperAdmin(User user) {
        return user.getRoles().stream().anyMatch(role -> role.getName() == UserRole.ROLE_SUPER_ADMIN);
    }

    /** The super administrators, ordered by username. */
    public List<SuperAdmin> getSuperAdmins() {
        List<User> users = userRepository.findAllWithRole(UserRole.ROLE_SUPER_ADMIN);
        Map<String, Participant> participants = participantRepository.findAllByEmailIn(users.stream().map(User::getUsername).toList()).stream()
                .collect(Collectors.toMap(Participant::getEmail, Function.identity(), (first, second) -> first));
        return users.stream()
                .map(user -> new SuperAdmin(user.getId(), user.getUsername(),
                        participants.containsKey(user.getUsername()) ? participants.get(user.getUsername()).getFullname() : user.fallbackName()))
                .sorted(java.util.Comparator.comparing(SuperAdmin::username))
                .toList();
    }

    /** Makes an account a super administrator (idempotent); deleted or unknown accounts are {@code 404}. */
    @Transactional
    public List<SuperAdmin> grantSuperAdmin(String id, String grantedBy) {
        User user = findUser(id);
        if (!isSuperAdmin(user)) {
            user.getRoles().add(findOrCreateRole(UserRole.ROLE_SUPER_ADMIN));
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
        User user = findUser(id);
        if (isSuperAdmin(user)) {
            if (userRepository.findAllWithRole(UserRole.ROLE_SUPER_ADMIN).size() <= 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot revoke the last super administrator");
            }
            user.getRoles().removeIf(role -> role.getName() == UserRole.ROLE_SUPER_ADMIN);
            if (user.getRoles().isEmpty()) {
                user.getRoles().add(findOrCreateRole(UserRole.ROLE_USER));
            }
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
        if (username == null || username.isBlank() || !userRepository.findAllWithRole(UserRole.ROLE_SUPER_ADMIN).isEmpty()) {
            return false;
        }
        Optional<User> user = userRepository.findFirstByUsernameIgnoreCaseAndDeletedAtIsNull(username.trim());
        if (user.isEmpty()) {
            log.warn("app.bootstrapSuperAdmin: no account {} yet, no super administrator granted", username);
            return false;
        }
        user.get().getRoles().add(findOrCreateRole(UserRole.ROLE_SUPER_ADMIN));
        userRepository.save(user.get());
        log.warn("app.bootstrapSuperAdmin: {} is the first super administrator", user.get().getUsername());
        return true;
    }

    /** A super administrator as listed on the platform: no further data of the account. */
    public record SuperAdmin(String id, String username, String name) {
    }

    private UserOverview toOverview(User user, Participant participant) {
        return new UserOverview(
                user.getId(),
                user.getUsername(),
                participant != null ? participant.getFullname() : null,
                // the platform role is not shown to the administrators of the club (they cannot change it either)
                user.getRoles().stream().map(Role::getName).filter(role -> role != UserRole.ROLE_SUPER_ADMIN).map(UserRole::name).sorted().toList(),
                user.getPermissions().stream().map(UserPermission::name).sorted().toList());
    }
}

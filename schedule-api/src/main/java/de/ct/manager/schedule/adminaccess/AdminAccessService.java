package de.ct.manager.schedule.adminaccess;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.adminaccess.AdminAccessDtos.AccessRequest;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.AccessStatus;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.Enrolment;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.InvitationResponse;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.SetupInfo;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.SetupRequest;
import de.ct.manager.schedule.adminaccess.AdminAccessDtos.SignInRequest;
import de.ct.manager.schedule.authentication.AccountClubs;
import de.ct.manager.schedule.authentication.AccountClubs.AccountClub;
import de.ct.manager.schedule.authentication.JwtResponse;
import de.ct.manager.schedule.authentication.SignInAttempts;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.InClub;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.util.AppName;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.TenantMembership;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.util.SecretCipher;
import lombok.extern.slf4j.Slf4j;

/**
 * The admin access: administrators and super administrators sign in with e-mail, local password and a one-time code of an
 * authenticator app, without Vereinsflieger and whether or not an API key is set. They set it up themselves (signed in,
 * personal settings) or through a one-time link. An account has an access once a readable TOTP secret is stored.
 */
@Service
@Slf4j
public class AdminAccessService {

    static final int MAX_FAILED_ATTEMPTS = 5;
    /** Per address, generous: several administrators may share one, and behind a proxy everybody does. */
    static final int MAX_FAILED_ATTEMPTS_PER_ADDRESS = 50;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    static final Duration INVITATION_VALIDITY = Duration.ofHours(72);
    private static final Duration ENROLMENT_VALIDITY = Duration.ofMinutes(30);
    static final int MIN_PASSWORD_LENGTH = 12;
    /** BCrypt ignores (and the encoder refuses) everything beyond. */
    private static final int MAX_PASSWORD_BYTES = 72;
    private static final int TOKEN_BYTES = 32;

    private final UserRepository userRepository;
    private final MembershipService memberships;
    private final AdminInvitationRepository invitationRepository;
    private final PasswordEncoder passwordEncoder;
    private final SecretCipher cipher;
    private final JwtUtils jwtUtils;
    private final AccountClubs accountClubs;
    private final InClub inClub;
    private final Tenants tenants;
    private final TransactionTemplate transaction;
    private final String issuer;
    /** Checked for accounts without access, so the answer takes as long as for a wrong password. */
    private final String unusableHash;
    private final SecureRandom random = new SecureRandom();
    private final SignInAttempts attempts = new SignInAttempts("Admin sign in", MAX_FAILED_ATTEMPTS, LOCK_DURATION);
    private final SignInAttempts addressAttempts = new SignInAttempts("Admin sign in", MAX_FAILED_ATTEMPTS_PER_ADDRESS, LOCK_DURATION);
    private Clock clock = Clock.systemUTC();

    public AdminAccessService(UserRepository userRepository, MembershipService memberships, AdminInvitationRepository invitationRepository, PasswordEncoder passwordEncoder,
            SecretCipher cipher, JwtUtils jwtUtils, AccountClubs accountClubs, InClub inClub, Tenants tenants, PlatformTransactionManager transactionManager,
            @Value("${app.totpIssuer:" + AppName.SHORT + "}") String issuer) {
        this.userRepository = userRepository;
        this.memberships = memberships;
        this.invitationRepository = invitationRepository;
        this.passwordEncoder = passwordEncoder;
        this.cipher = cipher;
        this.jwtUtils = jwtUtils;
        this.accountClubs = accountClubs;
        this.inClub = inClub;
        this.tenants = tenants;
        this.transaction = new TransactionTemplate(transactionManager);
        this.issuer = issuer;
        this.unusableHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    // --- sign in -----------------------------------------------------------------------------------------------------

    /**
     * Administrators sign in to the club of the request, super administrators also without one. Same answer
     * ({@code 401}) for unknown accounts, accounts without access or administrator role, a wrong password, a wrong or used
     * code and a club that does not trust the account yet (see {@link #invitationOf}); {@code 429} when locked, {@code 503} without encryption key (no code can be checked).
     */
    @Transactional
    public JwtResponse signIn(SignInRequest request, String address) {
        if (!cipher.isAvailable()) {
            log.error("Admin sign in refused: no encryption key configured (app.settingsEncryptionKey)");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The admin sign in is not configured");
        }
        String username = request.username().trim();
        String key = SignInAttempts.key(username);
        attempts.requireUnlocked(key, clock);
        addressAttempts.requireUnlocked(address, clock);

        User user = userRepository.findFirstByUsernameIgnoreCaseAndDeletedAtIsNull(username).orElse(null);
        Optional<AdminInvitation> invitation = invitationOf(user, request.invitation());
        boolean open = invitation.isPresent() || (user != null && memberships.find(user).map(TenantMembership::isOpenToAccount).orElse(true));
        if (verify(user, request.password(), request.totp()).isEmpty() || !open) {
            attempts.recordFailure(key, clock);
            addressAttempts.recordFailure(address, clock);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        attempts.clear(key);
        invitation.ifPresent(used -> {
            used.setUsedAt(clock.instant());
            invitationRepository.save(used);
            memberships.trustAccount(user);
        });
        log.info("User {} signed in through the admin sign in", user.getUsername());
        return session(user);
    }

    /** The step of the code if password and code open the access of the user, which uses the code up; else empty. */
    private OptionalLong verify(User user, String password, String code) {
        Optional<String> secret = user == null ? Optional.empty() : secretOf(user);
        boolean passwordMatches = passwordEncoder.matches(password, secret.isPresent() ? user.getPassword() : unusableHash);
        if (secret.isEmpty() || !passwordMatches || !isEligible(user)) {
            return OptionalLong.empty();
        }
        OptionalLong step = Totp.matchingStep(secret.get(), code, clock.instant());
        if (step.isEmpty() || userRepository.useTotpStep(user.getId(), step.getAsLong()) == 0) {
            return OptionalLong.empty();
        }
        return step;
    }

    /**
     * A link of the current club for this account. Who has an access from elsewhere does not change it with the link, but
     * shows with both that the account is meant: from then on it opens the club.
     */
    private Optional<AdminInvitation> invitationOf(User user, String token) {
        return user == null || token == null || token.isBlank() ? Optional.empty()
                : openInvitation(token).filter(invitation -> invitation.getUser().getId().equals(user.getId())
                        && invitation.getTenantId() != null && invitation.getTenantId().equals(TenantContext.current()));
    }

    private JwtResponse session(User user) {
        UserDetailsImpl details = memberships.details(user);
        return JwtResponse.of(jwtUtils.generateJwtToken(details, LoginMethod.ADMIN), details, null);
    }

    /** Whether the account has a usable admin access; only for super administrators about each other. */
    public boolean hasAccess(User user) {
        return secretOf(user).isPresent();
    }

    // --- own access --------------------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public AccessStatus status(String username, LoginMethod loginMethod) {
        return toStatus(findByUsername(username), loginMethod);
    }

    private AccessStatus toStatus(User user, LoginMethod loginMethod) {
        boolean configured = secretOf(user).isPresent();
        return new AccessStatus(isEligible(user), configured, !configured && needsPassword(user, loginMethod), cipher.isAvailable());
    }

    @Transactional(readOnly = true)
    public Enrolment startOwnEnrolment(String username) {
        User user = findEligible(username);
        requireCipher();
        return newEnrolment(user);
    }

    /**
     * Sets up the own access or changes it. An existing access needs the current password and code; the first setup only
     * the password, if the user signed in with one (a session alone must not be enough to leave a lasting access).
     */
    @Transactional
    public AccessStatus saveOwnAccess(String username, LoginMethod loginMethod, AccessRequest request) {
        User user = findEligible(username);
        requireCipher();
        boolean configured = secretOf(user).isPresent();
        boolean newPassword = StringUtils.hasText(request.password());
        boolean newAuthenticator = StringUtils.hasText(request.enrolment());
        if (configured ? !newPassword && !newAuthenticator : !newPassword || !newAuthenticator) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password or authenticator missing");
        }
        // what is wrong with the new values first, so the current code is not used up for nothing
        if (newPassword) {
            checkPassword(user, request.password());
        }
        NewSecret secret = newAuthenticator ? checkEnrolment(user, request.enrolment(), request.totp()) : null;

        if (configured || needsPassword(user, loginMethod)) {
            String key = SignInAttempts.key(user.getUsername());
            attempts.requireUnlocked(key, clock);
            String currentPassword = request.currentPassword() == null ? "" : request.currentPassword();
            boolean valid;
            if (configured) {
                OptionalLong step = verify(user, currentPassword, request.currentTotp());
                valid = step.isPresent();
                // the user is saved as a whole below, with the code just used up
                step.ifPresent(user::setTotpLastStep);
            } else {
                valid = passwordEncoder.matches(currentPassword, user.getPassword());
            }
            if (!valid) {
                attempts.recordFailure(key, clock);
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The current password or code is wrong");
            }
            attempts.clear(key);
        }
        apply(user, newPassword ? request.password() : null, secret);
        log.info("User {} {} their admin access", username, configured ? "changed" : "set up");
        return toStatus(user, loginMethod);
    }

    /**
     * Accounts created by the Vereinsflieger sign in have a random hash nobody knows the password for. It looks like any
     * other, so only the way the user signed in tells. Where other clubs or the platform depend on the account, the
     * Vereinsflieger of one club does not vouch for it: without a password only a link of a super administrator helps.
     */
    private boolean needsPassword(User user, LoginMethod loginMethod) {
        return loginMethod != LoginMethod.VF || !accountClubs.isOnlyHere(user);
    }

    // --- links -------------------------------------------------------------------------------------------------------

    /**
     * Creates a one-time link for another administrator; an earlier unused one of the same creator is void. Links of
     * administrators set up an access but never change one, nor touch super administrators; the creator is not told
     * (see {@link #changesAccess}). Links of super administrators reset an existing access.
     */
    @Transactional
    public InvitationResponse invite(String userId, UserDetailsImpl caller) {
        return invite(userId, caller, true);
    }

    /**
     * A link of a super administrator for the first administrator of the current club. An access they have from elsewhere
     * stays: they sign in with it and the link ({@link #invitationOf}).
     */
    @Transactional
    public InvitationResponse inviteFirstAdministrator(String userId, UserDetailsImpl caller) {
        return invite(userId, caller, false);
    }

    private InvitationResponse invite(String userId, UserDetailsImpl caller, boolean mayReset) {
        User creator = findByUsername(caller.getUsername());
        User user = userRepository.findByIdAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getId().equals(creator.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Change your own access in the personal settings");
        }
        // accounts of other clubs are unknown here, except for super administrators among themselves
        if (memberships.find(user).isEmpty() && !(creator.isSuperAdmin() && user.isSuperAdmin())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }
        // that somebody is a super administrator is only known to super administrators
        if (!memberships.isAdmin(user) && !(creator.isSuperAdmin() && user.isSuperAdmin())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only administrators have an admin access");
        }
        requireCipher();
        invitationRepository.deleteOpenOfUserBy(user, creator);

        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        AdminInvitation invitation = new AdminInvitation();
        invitation.setUser(user);
        invitation.setCreatedBy(creator);
        invitation.setPurpose(mayReset && creator.isSuperAdmin() && secretOf(user).isPresent()
                ? AdminInvitation.Purpose.PASSWORD_RESET : AdminInvitation.Purpose.ADMIN_SETUP);
        invitation.setTenantId(invitation.getPurpose() == AdminInvitation.Purpose.ADMIN_SETUP ? TenantContext.current() : null);
        invitation.setTokenHash(hash(token));
        invitation.setCreatedAt(now);
        invitation.setExpiresAt(now.plus(INVITATION_VALIDITY));
        invitationRepository.save(invitation);
        log.info("User {} created an admin access link for {}", creator.getUsername(), user.getUsername());
        return new InvitationResponse(token, invitation.getExpiresAt());
    }

    public SetupInfo checkSetup(String token) {
        return inClubOf(token, () -> check(token));
    }

    private SetupInfo check(String token) {
        AdminInvitation invitation = findInvitation(token);
        boolean changeable = changesAccess(invitation);
        if (changeable) {
            requireCipher();
        }
        return new SetupInfo(invitation.getUser().getUsername(), invitation.getPurpose() == AdminInvitation.Purpose.PASSWORD_RESET,
                changeable, changeable ? newEnrolment(invitation.getUser()) : null, invitation.getTenantId());
    }

    /** Sets password and authenticator through a link, uses it up and signs in (the code just entered works only once). */
    public JwtResponse completeSetup(SetupRequest request) {
        return inClubOf(request.token(), () -> complete(request));
    }

    /**
     * The link tells the club, nobody is asked for it: the one it was created in, else the first one in which the account is
     * administrator, or none (super administrators).
     */
    private <T> T inClubOf(String token, Supplier<T> work) {
        AdminInvitation invitation = invitationRepository.findByTokenHash(hash(token.trim())).orElse(null);
        String tenantId = invitation == null ? null : invitation.getTenantId();
        if (invitation != null && tenantId == null) {
            tenantId = accountClubs.of(invitation.getUser()).stream().filter(AccountClub::admin).map(club -> club.tenant().id()).findFirst().orElse(null);
        }
        return inClub.call(tenants.isActive(tenantId) ? tenantId : null, () -> transaction.execute(status -> work.get()));
    }

    private JwtResponse complete(SetupRequest request) {
        AdminInvitation invitation = findInvitation(request.token());
        if (!changesAccess(invitation)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This link does not change the access of the account");
        }
        requireCipher();
        User user = invitation.getUser();
        checkPassword(user, request.password());
        NewSecret secret = checkEnrolment(user, request.enrolment(), request.totp());

        invitation.setUsedAt(clock.instant());
        invitationRepository.saveAndFlush(invitation);
        apply(user, request.password(), secret);
        attempts.clear(SignInAttempts.key(user.getUsername()));
        log.info("User {} set up their admin access through a link of {}", user.getUsername(), invitation.getCreatedBy().getUsername());
        return session(user);
    }

    /** An open link whose account and creator still hold the roles it was created with; anything else is {@code 404}. */
    private AdminInvitation findInvitation(String token) {
        return openInvitation(token).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "The link is invalid or expired"));
    }

    private Optional<AdminInvitation> openInvitation(String token) {
        return invitationRepository.findByTokenHash(hash(token.trim()))
                .filter(invitation -> invitation.getUsedAt() == null && invitation.getExpiresAt().isAfter(clock.instant()))
                .filter(invitation -> isEligible(invitation.getUser()) && invitation.getCreatedBy() != null && isEligible(invitation.getCreatedBy()));
    }

    /**
     * Whether the link may set the access. Otherwise an administrator could take over a super administrator or a member of
     * another club (whose password it is, too) by using a link themselves.
     */
    private boolean changesAccess(AdminInvitation invitation) {
        User user = invitation.getUser();
        if (invitation.getCreatedBy().isSuperAdmin()) {
            return invitation.getPurpose() == AdminInvitation.Purpose.PASSWORD_RESET || secretOf(user).isEmpty();
        }
        return invitation.getPurpose() == AdminInvitation.Purpose.ADMIN_SETUP && !user.isSuperAdmin() && secretOf(user).isEmpty()
                && accountClubs.isOnlyHere(user);
    }

    // --- shared ------------------------------------------------------------------------------------------------------

    private record NewSecret(String secret, long step) {
    }

    private Enrolment newEnrolment(User user) {
        String secret = Totp.newSecret();
        String content = clock.instant().plus(ENROLMENT_VALIDITY).getEpochSecond() + ":" + secret;
        return new Enrolment(cipher.encrypt(content, enrolmentContext(user)), secret, Totp.uri(issuer, user.getUsername(), secret));
    }

    private NewSecret checkEnrolment(User user, String enrolment, String code) {
        String[] content;
        try {
            content = cipher.decrypt(enrolment, enrolmentContext(user)).split(":", 2);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown authenticator setup");
        }
        if (Long.parseLong(content[0]) < clock.instant().getEpochSecond()) {
            throw new ResponseStatusException(HttpStatus.GONE, "The authenticator setup has expired");
        }
        OptionalLong step = Totp.matchingStep(content[1], code, clock.instant());
        if (step.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The code of the authenticator app is wrong");
        }
        return new NewSecret(content[1], step.getAsLong());
    }

    private static void checkPassword(User user, String password) {
        if (password.length() < MIN_PASSWORD_LENGTH || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES
                || password.equalsIgnoreCase(user.getUsername())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The password must have 12 to 72 characters and not be the e-mail address");
        }
    }

    private void apply(User user, String password, NewSecret secret) {
        if (password != null) {
            user.setPassword(passwordEncoder.encode(password));
        }
        if (secret != null) {
            user.setTotpSecret(cipher.encrypt(secret.secret(), secretContext(user)));
            user.setTotpLastStep(secret.step());
        }
        userRepository.saveAndFlush(user);
        // links created before must not change the access that was just set
        invitationRepository.deleteOpenOfUser(user);
        memberships.trustAccount(user);
    }

    /** The TOTP secret; empty without one and when it cannot be read (encryption key changed): no access then. */
    private Optional<String> secretOf(User user) {
        if (user.getTotpSecret() == null || !cipher.isAvailable()) {
            return Optional.empty();
        }
        try {
            return Optional.of(cipher.decrypt(user.getTotpSecret(), secretContext(user)));
        } catch (IllegalStateException e) {
            log.error("The authenticator secret of {} cannot be decrypted, the admin access has to be set up anew: {}", user.getUsername(), e.getMessage());
            return Optional.empty();
        }
    }

    private boolean isEligible(User user) {
        return !user.isDeleted() && (user.isSuperAdmin() || memberships.isAdmin(user));
    }

    private User findEligible(String username) {
        User user = findByUsername(username);
        if (!isEligible(user)) {
            throw new AccessDeniedException("Only administrators have an admin access");
        }
        return user;
    }

    private User findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private void requireCipher() {
        if (!cipher.isAvailable()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No encryption key configured, no admin access can be set up");
        }
    }

    private static String secretContext(User user) {
        return "totp:" + user.getId();
    }

    private static String enrolmentContext(User user) {
        return "totp-enrolment:" + user.getId();
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // for tests
    void setClock(Clock clock) {
        this.clock = clock;
    }

    void resetAttempts() {
        attempts.clearAll();
        addressAttempts.clearAll();
    }
}

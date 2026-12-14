package de.ct.manager.schedule.authentication;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.authentication.AccountClubs.AccountClub;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.InClub;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.TenantMembership;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import lombok.extern.slf4j.Slf4j;

/** Accounts that belong to several clubs: which one to sign in to, changing it, joining another one. */
@Service
@Slf4j
public class ClubSignInService {

    private final UserRepository userRepository;
    private final ParticipantRepository participantRepository;
    private final MembershipService memberships;
    private final AccountClubs accountClubs;
    private final InClub inClub;
    private final PasswordEncoder encoder;
    private final JwtUtils jwtUtils;
    /** Checked for unknown accounts, so the answer takes as long as for a wrong password. */
    private final String unusableHash;

    public ClubSignInService(UserRepository userRepository, ParticipantRepository participantRepository, MembershipService memberships, AccountClubs accountClubs,
            InClub inClub, PasswordEncoder encoder, JwtUtils jwtUtils) {
        this.userRepository = userRepository;
        this.participantRepository = participantRepository;
        this.memberships = memberships;
        this.accountClubs = accountClubs;
        this.inClub = inClub;
        this.encoder = encoder;
        this.jwtUtils = jwtUtils;
        this.unusableHash = encoder.encode(UUID.randomUUID().toString());
    }

    /**
     * The local sign in without a club, while there are several: straight into the only one of the account, else the ones
     * to choose from. Clubs with a Vereinsflieger key are not among them, and an account that only belongs to such is
     * refused like an unknown one.
     */
    public JwtResponse signIn(LoginRequest request) {
        User user = request.getUsername() == null ? null : userRepository.findByUsername(request.getUsername()).filter(account -> !account.isDeleted()).orElse(null);
        String password = request.getPassword() == null ? "" : request.getPassword();
        boolean passwordMatches = encoder.matches(password, user == null ? unusableHash : user.getPassword());
        List<AccountClub> local = accountClubs.of(user).stream().filter(club -> !club.vfLogin()).toList();
        List<AccountClub> clubs = passwordMatches ? local.stream().filter(club -> club.opensTo(LoginMethod.LOCAL)).toList() : openedByClubPassword(local, password);
        if (clubs.isEmpty()) {
            throw new BadCredentialsException("Bad credentials");
        }
        if (clubs.size() > 1) {
            return JwtResponse.choose(clubs.stream().map(AccountClub::tenant)
                    .map(tenant -> new JwtResponse.Choice(tenant.id(), tenant.name(), tenant.shortName())).toList());
        }
        return open(user, clubs.getFirst().tenant().id(), passwordMatches ? LoginMethod.LOCAL : LoginMethod.CLUB);
    }

    /** The clubs with a password of their own that fits. Without any, one check is made all the same: it takes as long. */
    private List<AccountClub> openedByClubPassword(List<AccountClub> clubs, String password) {
        List<AccountClub> withPassword = clubs.stream().filter(club -> club.clubPassword() != null).toList();
        if (withPassword.isEmpty()) {
            encoder.matches(password, unusableHash);
        }
        return withPassword.stream().filter(club -> encoder.matches(password, club.clubPassword())).toList();
    }

    /**
     * The sign in to the current club with the password that only opens this one ({@link TenantMembership#getPassword()}),
     * after the one of the account did not fit; empty if it does not fit either.
     */
    @Transactional(readOnly = true)
    public Optional<JwtResponse> signInWithClubPassword(LoginRequest request) {
        User user = request.getUsername() == null ? null : userRepository.findByUsername(request.getUsername()).orElse(null);
        String hash = memberships.find(user).map(TenantMembership::getPassword).orElse(null);
        String password = request.getPassword() == null ? "" : request.getPassword();
        if (!encoder.matches(password, hash == null ? unusableHash : hash) || hash == null) {
            return Optional.empty();
        }
        UserDetailsImpl details = memberships.details(user, LoginMethod.CLUB);
        return Optional.of(JwtResponse.of(jwtUtils.generateJwtToken(details, LoginMethod.CLUB), details, null));
    }

    /** Whether the password of the account, which was right, opens the current club. */
    @Transactional(readOnly = true)
    public boolean isOpenToAccount(String username) {
        User user = userRepository.findByUsername(username).orElse(null);
        return memberships.find(user).map(TenantMembership::isOpenToAccount).orElseGet(() -> user != null && user.isSuperAdmin());
    }

    private JwtResponse open(User user, String tenantId, LoginMethod loginMethod) {
        return inClub.call(tenantId, () -> {
            UserDetailsImpl details = memberships.details(user, loginMethod);
            return JwtResponse.of(jwtUtils.generateJwtToken(details, loginMethod), details, null);
        });
    }

    /** {@code open} false: to get there the account has to sign in anew, through the Vereinsflieger of the club. */
    public record OwnClub(String id, String slug, String name, String shortName, boolean current, boolean open) {
    }

    /**
     * The clubs of the signed in account. A sign in that only proves something to the current one does not learn about the
     * others, and no one about a club that does not trust the account yet.
     */
    public List<OwnClub> ownClubs(String username, LoginMethod loginMethod) {
        String current = TenantContext.current();
        boolean byAccount = loginMethod == LoginMethod.LOCAL || loginMethod == LoginMethod.ADMIN;
        return accountClubs.of(userRepository.findByUsername(username).orElse(null)).stream()
                .filter(club -> club.tenant().id().equals(current) || (byAccount && club.byAccount()))
                .map(club -> new OwnClub(club.tenant().id(), club.tenant().slug(), club.tenant().name(), club.tenant().shortName(),
                        club.tenant().id().equals(current), club.tenant().id().equals(current) || club.opensTo(loginMethod)))
                .toList();
    }

    /** A session in another own club; {@code 404} for any other club, {@code 409} if it needs its own sign in. */
    public JwtResponse switchTo(String tenantId, String username, LoginMethod loginMethod) {
        User user = userRepository.findByUsername(username).orElse(null);
        ownClubs(username, loginMethod).stream().filter(own -> own.id().equals(tenantId)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Club not found"));
        AccountClub club = accountClubs.of(user).stream().filter(own -> own.tenant().id().equals(tenantId)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Club not found"));
        if (!club.opensTo(loginMethod)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Sign in to this club");
        }
        log.info("User {} changed to the club {}", username, club.tenant().slug());
        return open(user, tenantId, loginMethod);
    }

    /**
     * Registers with the key the club gave the member. Somebody with an account (of another club) becomes a member with it:
     * with its password, or else with one that only opens this club, as the key says nothing about who owns the account.
     * The answer is the same for an e-mail address without account. Who already is a member cannot register again, unless
     * the club only added them ({@link TenantMembership#isPending()}) without any right: those get their password here.
     */
    @Transactional
    public boolean register(SignupRequest request) {
        String key = participantRepository.findByEmail(request.getUsername()).map(Participant::getRegistrationKey).orElse(null);
        if (key == null || !key.equals(request.getRegistrationKey()) || request.getPassword() == null) {
            return false;
        }
        User user = userRepository.findByUsername(request.getUsername()).orElse(null);
        TenantMembership member = memberships.find(user).orElse(null);
        // the key is no secret of the member: administrators of the members could otherwise take over an account with rights
        if (member != null && (!member.isPending() || member.isAdmin() || !member.getPermissions().isEmpty())) {
            return false;
        }
        // both in any case, so that the answer takes as long
        String hash = encoder.encode(request.getPassword());
        boolean passwordMatches = encoder.matches(request.getPassword(), user == null ? unusableHash : user.getPassword());
        if (user == null) {
            memberships.createAccount(request.getUsername(), hash, null);
            return true;
        }
        TenantMembership membership = memberships.join(user, null);
        membership.setPending(false);
        if (!passwordMatches && member != null && !user.isSuperAdmin() && user.getTotpSecret() == null && accountClubs.isOnlyHere(user)) {
            // made by this club and never used: the password becomes the one of the account
            user.setPassword(hash);
        } else {
            membership.setPassword(passwordMatches ? null : hash);
        }
        return true;
    }
}

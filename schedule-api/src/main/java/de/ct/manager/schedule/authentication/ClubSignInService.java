package de.ct.manager.schedule.authentication;

import java.util.List;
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
        List<AccountClub> clubs = passwordMatches && user != null
                ? accountClubs.of(user).stream().filter(club -> club.opensTo(LoginMethod.LOCAL)).toList() : List.of();
        if (clubs.isEmpty()) {
            throw new BadCredentialsException("Bad credentials");
        }
        if (clubs.size() > 1) {
            return JwtResponse.choose(clubs.stream().map(AccountClub::tenant)
                    .map(tenant -> new JwtResponse.Choice(tenant.id(), tenant.name(), tenant.shortName())).toList());
        }
        return open(user, clubs.getFirst().tenant().id(), LoginMethod.LOCAL);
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

    /** The clubs of the signed in account. */
    public List<OwnClub> ownClubs(String username, LoginMethod loginMethod) {
        String current = TenantContext.current();
        return accountClubs.of(userRepository.findByUsername(username).orElse(null)).stream()
                .map(club -> new OwnClub(club.tenant().id(), club.tenant().slug(), club.tenant().name(), club.tenant().shortName(),
                        club.tenant().id().equals(current), club.tenant().id().equals(current) || club.opensTo(loginMethod)))
                .toList();
    }

    /** A session in another own club; {@code 404} for any other club, {@code 409} if it needs its own sign in. */
    public JwtResponse switchTo(String tenantId, String username, LoginMethod loginMethod) {
        User user = userRepository.findByUsername(username).orElse(null);
        AccountClub club = accountClubs.of(user).stream().filter(own -> own.tenant().id().equals(tenantId)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Club not found"));
        if (!club.opensTo(loginMethod)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Sign in to this club");
        }
        log.info("User {} changed to the club {}", username, club.tenant().slug());
        return open(user, tenantId, loginMethod);
    }

    /**
     * Registers with the key the club gave the member. Somebody with an account (of another club) becomes a member with it
     * and has to know its password, which stays. Every refusal is the same: it must not tell whether the account exists.
     */
    @Transactional
    public boolean register(SignupRequest request) {
        String key = participantRepository.findByEmail(request.getUsername()).map(Participant::getRegistrationKey).orElse(null);
        if (key == null || !key.equals(request.getRegistrationKey()) || request.getPassword() == null) {
            return false;
        }
        User user = userRepository.findByUsername(request.getUsername()).orElse(null);
        if (user == null) {
            memberships.createAccount(request.getUsername(), encoder.encode(request.getPassword()), null);
            return true;
        }
        if (memberships.find(user).isPresent() || !encoder.matches(request.getPassword(), user.getPassword())) {
            return false;
        }
        memberships.join(user, null);
        return true;
    }
}

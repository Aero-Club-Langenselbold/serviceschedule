package de.ct.manager.schedule.authentication;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.authentication.ClubSignInService.OwnClub;
import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.plugins.vf.VFConnector;
import de.ct.manager.schedule.security.AuthTokenFilter;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/auth")
@Slf4j
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtUtils jwtUtils;
    private final VFConnector vfConnector;
    private final VFApiKeyStore vfApiKeyStore;
    private final ClubSignInService clubSignIn;
    private final Tenants tenants;

    public AuthController(AuthenticationManager authenticationManager, JwtUtils jwtUtils, VFConnector vfConnector, VFApiKeyStore vfApiKeyStore,
            ClubSignInService clubSignIn, Tenants tenants) {
        this.authenticationManager = authenticationManager;
        this.clubSignIn = clubSignIn;
        this.tenants = tenants;
        this.jwtUtils = jwtUtils;
        this.vfConnector = vfConnector;
        this.vfApiKeyStore = vfApiKeyStore;
    }

    /**
     * Public: how members sign in. Only whether a Vereinsflieger API key is set (never the key) and then the security
     * question (never the answer). Of the club in the parameter {@code tenant} or the only one; without a club the local
     * sign in.
     */
    @GetMapping("/login-options")
    public ResponseEntity<LoginOptions> loginOptions() {
        String tenantId = TenantContext.current();
        boolean vfLogin = tenantId != null && vfApiKeyStore.isEnabled();
        return ResponseEntity.ok(new LoginOptions(vfLogin, vfLogin ? vfApiKeyStore.securityQuestion().orElse(null) : null,
                tenantId == null ? null : tenants.modules(tenantId)));
    }

    /**
     * Signs in to the club in the parameter {@code tenant} or the only one, through its Vereinsflieger or locally. Without
     * a club, while there are several, the local sign in finds it ({@link ClubSignInService#signIn}).
     */
    @PostMapping("/signin")
    public ResponseEntity<JwtResponse> authenticateUser(@Valid @RequestBody LoginRequest loginRequest, @RequestParam(name = AuthTokenFilter.CLUB_PARAMETER, required = false) String tenant) {
        if (TenantContext.current() == null) {
            if (StringUtils.hasText(tenant)) {
                throw new BadCredentialsException("Bad credentials");
            }
            return ResponseEntity.ok(clubSignIn.signIn(loginRequest));
        }
        Authentication authentication;
        LoginMethod loginMethod;

        if (vfApiKeyStore.isEnabled()) {
            // the security question keeps guesses away from Vereinsflieger: it is checked first and required with a key
            String correctAnswer = vfApiKeyStore.securityAnswer().orElse(null);
            if (correctAnswer == null || vfApiKeyStore.securityQuestion().isEmpty()) {
                log.error("Vereinsflieger sign in refused: no security question set");
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The sign in is not configured");
            }
            String answer = loginRequest.getSecurityAnswer();
            if (answer == null || !correctAnswer.equalsIgnoreCase(answer.trim())) {
                return ResponseEntity
                    .badRequest()
                    .build();
            }
            loginMethod = LoginMethod.VF;
            authentication = vfConnector.signIn(loginRequest);
        } else {
            loginMethod = LoginMethod.LOCAL;
            try {
                authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(loginRequest.getUsername(), loginRequest.getPassword()));
                if (!clubSignIn.isOpenToAccount(loginRequest.getUsername())) {
                    throw new BadCredentialsException("Bad credentials");
                }
            } catch (AuthenticationException e) {
                return ResponseEntity.ok(clubSignIn.signInWithClubPassword(loginRequest).orElseThrow(() -> e));
            }
        }

        SecurityContextHolder.getContext().setAuthentication(authentication);
        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
        String jwt = jwtUtils.generateJwtToken(userDetails, loginMethod);

        return ResponseEntity.ok(JwtResponse.of(jwt, userDetails, null));
    }

    /**
     * Only for clubs whose members sign in locally. Every other refusal has the same answer, whatever was wrong: whether
     * the e-mail address has an account must not be told.
     */
    @PostMapping("/signup")
    public ResponseEntity<MessageResponse> registerUser(@Valid @RequestBody SignupRequest signUpRequest) {
        if (TenantContext.current() == null || vfApiKeyStore.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The club has no registration");
        }
        if (!clubSignIn.register(signUpRequest)) {
            return ResponseEntity.badRequest().body(new MessageResponse("Error: Registration failed!"));
        }
        return ResponseEntity.ok(new MessageResponse("User registered successfully!"));
    }

    /** The clubs of the signed in account, to change between them. */
    @GetMapping("/tenants")
    public ResponseEntity<List<OwnClub>> ownClubs(@AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest request) {
        return ResponseEntity.ok(clubSignIn.ownClubs(currentUser.getUsername(), ownSession(request)));
    }

    @PostMapping("/switch-tenant/{id}")
    public ResponseEntity<JwtResponse> switchTenant(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser, HttpServletRequest request) {
        return ResponseEntity.ok(clubSignIn.switchTo(id, currentUser.getUsername(), ownSession(request)));
    }

    /** Somebody working as another user must not learn about, or get into, the other clubs of this user. */
    private LoginMethod ownSession(HttpServletRequest request) {
        String token = AuthTokenFilter.parseJwt(request);
        if (jwtUtils.getImpersonatorFromJwtToken(token) != null || jwtUtils.getClubWork(token) != null) {
            throw new AccessDeniedException("Not while working as another user or as a club");
        }
        return jwtUtils.getLoginMethod(token);
    }
}

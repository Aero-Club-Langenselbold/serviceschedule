package de.ct.manager.schedule.authentication;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.plugins.vf.VFConnector;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.user.Role;
import de.ct.manager.schedule.user.RoleRepository;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserRole;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;

@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/auth")
@Slf4j
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final ParticipantRepository participantRepository;
    private final PasswordEncoder encoder;
    private final JwtUtils jwtUtils;
    private final VFConnector vfConnector;
    private final VFApiKeyStore vfApiKeyStore;

    public AuthController(AuthenticationManager authenticationManager, UserRepository userRepository, RoleRepository roleRepository, ParticipantRepository participantRepository, PasswordEncoder encoder, JwtUtils jwtUtils, VFConnector vfConnector, VFApiKeyStore vfApiKeyStore) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.participantRepository = participantRepository;
        this.encoder = encoder;
        this.jwtUtils = jwtUtils;
        this.vfConnector = vfConnector;
        this.vfApiKeyStore = vfApiKeyStore;
    }

    /**
     * Public: how members sign in. Only whether a Vereinsflieger API key is set (never the key) and then the security
     * question (never the answer).
     */
    @GetMapping("/login-options")
    public ResponseEntity<LoginOptions> loginOptions() {
        boolean vfLogin = vfApiKeyStore.isEnabled();
        return ResponseEntity.ok(new LoginOptions(vfLogin, vfLogin ? vfApiKeyStore.securityQuestion().orElse(null) : null));
    }

    @PostMapping("/signin")
    public ResponseEntity<JwtResponse> authenticateUser(@Valid @RequestBody LoginRequest loginRequest) {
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
            authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(loginRequest.getUsername(), loginRequest.getPassword()));
        }

        SecurityContextHolder.getContext().setAuthentication(authentication);
        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
        String jwt = jwtUtils.generateJwtToken(userDetails, loginMethod);

        return ResponseEntity.ok(JwtResponse.of(jwt, userDetails, null));
    }

    @PostMapping("/signup")
    public ResponseEntity<MessageResponse> registerUser(@Valid @RequestBody SignupRequest signUpRequest) {
        if (userRepository.existsByUsername(signUpRequest.getUsername())) {
            return ResponseEntity
                .badRequest()
                .body(new MessageResponse("Error: Username is already taken!"));
        }

        Participant participant = participantRepository.findByEmail(signUpRequest.getUsername()).orElseThrow();
        if (participant.getRegistrationKey() == null || !participant.getRegistrationKey().equals(signUpRequest.getRegistrationKey())) {
            return ResponseEntity
                .badRequest()
                .body(new MessageResponse("Error: Registration key is invalid!"));
        }

        // Create new user's account
        Role userRole = roleRepository.findByName(UserRole.ROLE_USER)
                .orElseThrow(() -> new RuntimeException("Error: Role not found."));

        User user = new User(signUpRequest.getUsername(),
                        encoder.encode(signUpRequest.getPassword()));
        user.getRoles().add(userRole);

        userRepository.save(user);

        return ResponseEntity.ok(new MessageResponse("User registered successfully!"));
    }
}

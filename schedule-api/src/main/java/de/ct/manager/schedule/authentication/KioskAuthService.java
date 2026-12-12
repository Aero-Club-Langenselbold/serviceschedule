package de.ct.manager.schedule.authentication;

import java.time.Clock;
import java.time.Duration;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserService;
import lombok.extern.slf4j.Slf4j;

/**
 * Sign in through the kiosk mode with e-mail address and PIN. Works the same with and without the Vereinsflieger login,
 * the PIN is checked locally (users set it after a regular sign in). Users without PIN cannot sign in this way.
 * A PIN has only a million combinations, so a user is locked out of the kiosk sign in for a while after a few
 * failed attempts.
 */
@Service
@Slf4j
public class KioskAuthService {

    static final int MAX_FAILED_ATTEMPTS = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final UserRepository userRepository;
    private final UserService userService;
    private final JwtUtils jwtUtils;
    private final SignInAttempts attempts = new SignInAttempts("Kiosk sign in", MAX_FAILED_ATTEMPTS, LOCK_DURATION);
    private final AchievementService achievements;
    private Clock clock = Clock.systemUTC();

    public KioskAuthService(UserRepository userRepository, UserService userService, JwtUtils jwtUtils, AchievementService achievements) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.jwtUtils = jwtUtils;
        this.achievements = achievements;
    }

    public JwtResponse signIn(KioskLoginRequest request) {
        String username = request.username().trim();
        String key = username.toLowerCase(Locale.ROOT);
        attempts.requireUnlocked(key, clock);

        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null || !userService.matchesKioskPin(user, request.pin())) {
            attempts.recordFailure(key, clock);
            // same answer for unknown users, users without PIN and wrong PINs
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or PIN");
        }
        attempts.clear(key);

        UserDetailsImpl details = UserDetailsImpl.kiosk(user);
        achievements.award(user, Achievements.KIOSK_SIGNED_IN);
        log.info("User {} signed in through the kiosk mode", user.getUsername());
        return JwtResponse.of(jwtUtils.generateKioskToken(details), details, null);
    }

    // for tests
    void setClock(Clock clock) {
        this.clock = clock;
    }

    void resetAttempts() {
        attempts.clearAll();
    }
}
